package ru.custommusic.client;

import java.util.*;

/** Navigation survives renderer disposal. Discarded pages reload rather than retaining forms or scripts. */
public final class BrowserTab {
    private final List<String> entries = new ArrayList<>();
    private int position;
    public String title = "";
    public String error = "";
    private boolean failedLoad;
    public void loadStarted() { failedLoad = false; error = ""; }
    public void loadFailed(String message) { failedLoad = true; error = message; }
    /** CEF also emits load-end for a failed navigation; it must not erase its error. */
    public void loadEnded(String httpError) { if (!failedLoad) error = httpError; }
    public BrowserTab(String url) { entries.add(url); }
    public String url() { return entries.get(position); }
    public void navigate(String url) {
        if (url.equals(url())) return;
        entries.subList(position + 1, entries.size()).clear(); entries.add(url); position++;
        if (entries.size() > 200) { entries.removeFirst(); position--; }
        error = "";
    }
    public void redirected(String url) { if (!url.equals(url())) { String priorError = error; navigate(url); if (failedLoad) error = priorError; } }
    public boolean canBack() { return position > 0; }
    public boolean canForward() { return position + 1 < entries.size(); }
    public String back() { if (canBack()) position--; error = ""; return url(); }
    public String forward() { if (canForward()) position++; error = ""; return url(); }
}
