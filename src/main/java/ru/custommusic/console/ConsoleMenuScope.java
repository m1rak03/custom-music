package ru.custommusic.console;
/** Ephemeral menu identity: server sessions own the exact live object, not just its persistent UUID.
 * A client's initial tracking may arrive after menu-open, so it only captures the exact world. */
public record ConsoleMenuScope(Object origin,Object openedConsole,Object generation,boolean client){
 public boolean accepts(Object world,Object console,Object currentGeneration){return origin!=null&&origin==world&&console!=null&&(client||openedConsole==console&&generation!=null&&generation==currentGeneration);}
}
