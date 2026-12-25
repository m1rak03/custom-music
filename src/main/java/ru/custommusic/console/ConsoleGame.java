package ru.custommusic.console;
/** Shared deterministic game API. No Minecraft state, filesystem, network or audio. */
public interface ConsoleGame {
 int LEFT=1,RIGHT=2,UP=4,DOWN=8,A=16,B=32,VALID=63;
 void tick(int controls);
 default boolean supportsTwoPlayers(){return false;}
 default void partner(boolean connected){}
 default void tickTwo(int first,int second){tick(first);}
 ConsoleFrame frame();
 int stage(); // zero-based
 int elapsed(); // server ticks, not wall time
 int progress(); // 0..100
 boolean finished();
 int stages();
 default boolean stageAvailable(int stage){return stage>=0&&stage<stages();}
 void restart(int stage);
}
