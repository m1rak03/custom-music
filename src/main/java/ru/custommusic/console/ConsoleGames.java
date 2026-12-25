package ru.custommusic.console;
/** Registered local game catalogue. ID 0 reserved for racing, 1 for platformer, 2 for co-op. */
public final class ConsoleGames {
 private ConsoleGames(){}
 public static ConsoleGame open(int id,ConsoleRecords records){return switch(id){case 0->new SignalRally(records);case 1->new RelayRunner(records);case 2->new RelayWorkshop(records);default->null;};}
 public static boolean available(int id){return id>=0&&id<=2;}
}
