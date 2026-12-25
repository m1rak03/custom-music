package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Legacy save-format holder for decorative consoles. No sessions, ticking or client tracking. */
public final class GameConsoleEntity extends BlockEntity {
 private static final String[] LEGACY_KEYS={"Id","Owner","Display","DisplayPos","Records","GuestPlayer","GuestPad"};
 private CompoundTag legacy=new CompoundTag();
 public GameConsoleEntity(BlockPos p,BlockState s){super(CustomMusic.GAME_CONSOLE_ENTITY.get(),p,s);}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){
  super.saveAdditional(t,p);
  for(String key:LEGACY_KEYS)if(legacy.contains(key))t.put(key,legacy.get(key).copy());
 }
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){
  super.loadAdditional(t,p);
  legacy=new CompoundTag();
  for(String key:LEGACY_KEYS)if(t.contains(key))legacy.put(key,t.get(key).copy());
 }
}
