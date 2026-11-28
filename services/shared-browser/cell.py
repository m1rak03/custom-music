"""Start one immutable guest cell; stop the entire cell when any service dies."""
import os
import secrets
import signal
import subprocess
import time
from pathlib import Path


def main():
    if os.geteuid() != 0:
        raise RuntimeError("Cell initializer needs its restricted startup identity")
    for name in ("CUSTOMMUSIC_COMPUTER_UUID", "CUSTOMMUSIC_BROWSER_API_SECRET", "SELKIES_MASTER_TOKEN", "CUSTOMMUSIC_EGRESS_PROXY"):
        if not os.environ.get(name):
            raise RuntimeError("Missing cell setting: " + name)
    if not Path("/run/custommusic-isolated").is_file():
        raise RuntimeError("Provision firewall, then mount root-owned isolation marker")
    for directory, uid, mode in (("/tmp/guest",1000,0o700),("/tmp/capture",1001,0o700),("/tmp/shared",1001,0o770),("/tmp/pulse",1001,0o770)):
        p=Path(directory);p.mkdir(exist_ok=True);os.chown(p,uid,1002);os.chmod(p,mode)
    # Browser cannot read capture/supervisor credentials through /proc or profile files.
    auth=Path("/tmp/shared/Xauthority");auth.touch();os.chown(auth,1001,1002);os.chmod(auth,0o640)
    subprocess.run(["xauth","-f",str(auth),"add",":99",".",secrets.token_hex(16)],check=True)
    os.chown(auth,1001,1002);os.chmod(auth,0o640)
    display={"DISPLAY":":99","XAUTHORITY":str(auth),"PULSE_SERVER":"unix:/tmp/pulse/native","PATH":"/usr/local/bin:/usr/bin:/bin","LANG":"C.UTF-8"}
    guest=dict(display,HOME="/tmp/guest",XDG_RUNTIME_DIR="/tmp/guest")
    capture=dict(os.environ,**display,HOME="/tmp/capture",XDG_RUNTIME_DIR="/tmp/capture",CUSTOMMUSIC_ACTIVITY_FILE="/tmp/capture/viewers-active",PULSE_RUNTIME_PATH="/tmp/pulse")
    children=[]
    def start(argv, uid, env):
        child=subprocess.Popen(argv,user=uid,group=1002,extra_groups=[],env=env,start_new_session=True)
        children.append(child)
        return child
    def stop(*_):
        for child in children:
            if child.poll() is None:
                os.killpg(child.pid,signal.SIGCONT)
                os.killpg(child.pid,signal.SIGTERM)
        deadline=time.monotonic()+3
        while time.monotonic()<deadline and any(c.poll() is None for c in children):time.sleep(.1)
        for child in children:
            if child.poll() is None:os.killpg(child.pid,signal.SIGKILL)
    signal.signal(signal.SIGTERM,lambda *_: (_ for _ in ()).throw(KeyboardInterrupt()))
    try:
        start(["Xvfb",":99","-screen","0","1280x720x24","-nolisten","tcp","-auth",str(auth)],1001,capture)
        pulse=Path("/tmp/capture/pulse.conf");pulse.write_text("load-module module-native-protocol-unix socket=/tmp/pulse/native auth-group=capture auth-group-enable=1\nload-module module-null-sink sink_name=output\nset-default-sink output\n")
        os.chown(pulse,1001,1002)
        start(["pulseaudio","-n","--daemonize=no","--exit-idle-time=-1","--disallow-exit","--file="+str(pulse)],1001,capture)
        time.sleep(1)
        start(["openbox"],1000,guest)
        # No --no-sandbox and no certificate-error flags. Missing host user namespaces fail closed.
        browser=start(["chromium","--user-data-dir=/tmp/guest/profile","--start-maximized","--no-first-run","--no-default-browser-check","--proxy-server="+os.environ["CUSTOMMUSIC_EGRESS_PROXY"],"--proxy-bypass-list=<-loopback>","--force-webrtc-ip-handling-policy=disable_non_proxied_udp","--disable-background-networking","about:blank"],1000,guest)
        start(["selkies"],1001,capture)
        # Selkies must be reachable for the initial fail-closed token clear.
        import socket
        for _ in range(60):
            try:
                with socket.create_connection(("127.0.0.1",8080),timeout=.2):break
            except OSError:time.sleep(.25)
        else:raise RuntimeError("Selkies startup failed")
        start(["python3","/opt/custommusic/supervisor.py"],1001,capture)
        start(["nginx","-c","/opt/custommusic/front.conf","-g","daemon off;"],1001,capture)
        paused=False
        while all(c.poll() is None for c in children):
            marker=Path("/tmp/capture/viewers-active")
            active=marker.exists() and time.time()-marker.stat().st_mtime<10
            if paused==active:
                os.killpg(browser.pid,signal.SIGCONT if active else signal.SIGSTOP)
                paused=not active
            time.sleep(.25)
        raise RuntimeError("Guest cell service stopped; all tokens and capture processes are terminated")
    finally:
        stop()


if __name__=="__main__":main()
