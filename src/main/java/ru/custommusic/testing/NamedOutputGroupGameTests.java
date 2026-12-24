package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import ru.custommusic.*;
import ru.custommusic.NamedOutputGroupNetwork.*;
import ru.custommusic.network.MediaNetworks;

/** Entry-point, native world/lifecycle/codec checks. No sockets, client media or playback. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class NamedOutputGroupGameTests {
    private static final int MENU = 67;

    private static final class Actor extends ServerPlayer {
        Actor(ServerLevel level, UUID id) {
            super(level.getServer(), level, new GameProfile(id, "GroupUser"), ClientInformation.createDefault());
        }
        Actor(ServerLevel level) { this(level, UUID.randomUUID()); }
        @Override public boolean hasDisconnected() { return false; }
        @Override public void displayClientMessage(net.minecraft.network.chat.Component message, boolean overlay) {}
    }

    private record Room(ServerLevel level, BlockPos pos, ComputerEntity pc, SpeakerEntity speaker, DisplayEntity display) {}
    private static Room room(GameTestHelper h) {
        var level = h.getLevel();
        var p = h.absolutePos(new BlockPos(3, 1, 3));
        level.setBlockAndUpdate(p, CustomMusic.COMPUTER.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(), CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(2), CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(3), CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        level.setBlockAndUpdate(p.east().north(), CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(2).south(), CustomMusic.EQUIPMENT.get(AudioEquipment.AMPLIFIER).get().defaultBlockState());
        var pc = (ComputerEntity) level.getBlockEntity(p);
        pc.powered = true;
        MediaNetworks.flush(level);
        return new Room(level, p, pc, (SpeakerEntity) level.getBlockEntity(p.east().north()), (DisplayEntity) level.getBlockEntity(p.east(3)));
    }
    private static void open(Actor a, Room r) {
        a.setPos(r.pos.getCenter());
        a.containerMenu = new ComputerMenu(MENU, a.getInventory(), r.pos);
    }
    private static Snapshot read(Actor a, Room r, long nonce) {
        return NamedOutputGroupNetwork.query(a, new Request(r.pos, r.pc.id, MENU, nonce));
    }
    private static Intent command(Snapshot s, Operation op, UUID id, String name, List<Integer> handles) {
        return new Intent(s.pos(), s.device(), s.menuId(), s.nonce(), s.token(), s.revision(), op, id, name, handles);
    }
    private static Snapshot change(Actor a, Snapshot s, Operation op, UUID id, String name, List<Integer> handles) {
        return NamedOutputGroupNetwork.apply(a, command(s, op, id, name, handles));
    }
    private static int handle(Snapshot s, Kind k) {
        return s.outputs().stream().filter(o -> o.kind() == k).findFirst().orElseThrow().handle();
    }
    private static Snapshot create(Actor a, Room r, String name) {
        Snapshot s = read(a, r, 34L);
        return change(a, s, Operation.CREATE, null, name, List.of(handle(s, Kind.SPEAKER), handle(s, Kind.DISPLAY)));
    }
    private static Group group(Snapshot s, UUID id) {
        return s.groups().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }
    private static List<Integer> handles(Snapshot s) { return s.outputs().stream().map(Output::handle).toList(); }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void participantsEditPrivateGroupsAndControlOnlyChosenOutputs(GameTestHelper h) {
        var r = room(h);
        var alice = new Actor(r.level); var bob = new Actor(r.level);
        open(alice, r); open(bob, r);
        var before = read(alice, r, 33L);
        h.assertTrue(before != null && before.result() == Result.READY && before.groups().isEmpty() && before.outputs().size() == 2,
            "Only the wired emitter and display, not the amplifier, are offered from the computer");
        var save = change(alice, before, Operation.CREATE, null, "Кинозал", List.of(handle(before, Kind.SPEAKER)));
        h.assertTrue(save.result() == Result.OK && save.groups().size() == 1 && save.groups().getFirst().members().size() == 1, "Create persists exactly one selected member");
        var id = save.groups().getFirst().id();
        save = change(alice, save, Operation.ADD, id, "", List.of(handle(save, Kind.DISPLAY)));
        h.assertTrue(save.result() == Result.OK && group(save, id).members().size() == 2, "Add the visible display to the same group");
        save = change(alice, save, Operation.RENAME, id, "Зал", List.of());
        h.assertTrue(save.result() == Result.OK && group(save, id).name().equals("Зал"), "Renaming preserves the stable group UUID");
        var other = read(bob, r, 38);
        h.assertTrue(other != null && other.groups().isEmpty() && other.outputs().size() == 2, "Shared computer does not share Alice's personal group with Bob");
        var bobSave = change(bob, other, Operation.CREATE, null, "Зал", List.of());
        h.assertTrue(bobSave.result() == Result.OK && !bobSave.groups().getFirst().id().equals(id), "Same name in another personal collection creates a distinct group");
        r.speaker.volumePercent = 37; r.display.brightness = 71;
        var originalRoute = r.display.computerId;
        var disabled = change(alice, save, Operation.DISABLE, id, "", List.of());
        h.assertTrue(disabled.result() == Result.OK && !r.speaker.enabled && !r.display.enabled
            && r.speaker.volumePercent == 37 && r.display.brightness == 71 && java.util.Objects.equals(r.display.computerId, originalRoute), "DISABLE affects only power, not route, volume or brightness");
        var again = change(alice, disabled, Operation.DISABLE, id, "", List.of());
        h.assertTrue(again.result() == Result.OK && !r.speaker.enabled && !r.display.enabled, "Repeated DISABLE is idempotent");
        var one = change(alice, again, Operation.REMOVE, id, "", List.of(handle(again, Kind.DISPLAY)));
        var on = change(alice, one, Operation.ENABLE, id, "", List.of());
        h.assertTrue(on.result() == Result.OK && r.speaker.enabled && !r.display.enabled && group(on, id).members().size() == 1, "Removed screen is not controlled");
        var gone = change(alice, on, Operation.DELETE, id, "", List.of());
        h.assertTrue(gone.result() == Result.OK && gone.groups().isEmpty() && read(bob, r, 45L).groups().size() == 1, "Deletion leaves the second participant's group untouched");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void sameLocationReplacementNeverReceivesOldMembership(GameTestHelper h) {
        var r = room(h); var a = new Actor(r.level); open(a,r);
        var s = create(a, r, "Первая смена"); var id = s.groups().getFirst().id();
        var pos = r.speaker.getBlockPos();
        var placed = r.speaker.placedOutputId();
        var full = r.speaker.saveWithoutMetadata(r.level.registryAccess());
        var reload = new SpeakerEntity(pos, r.speaker.getBlockState());
        reload.loadWithComponents(full, r.level.registryAccess());
        h.assertTrue(placed != null && placed.equals(reload.placedOutputId()), "Ordinary world NBT reload restores the placed speaker identity");
        var tracking = r.speaker.getUpdateTag(r.level.registryAccess());
        h.assertTrue(full.getAllKeys().stream().anyMatch(k -> full.hasUUID(k) && full.getUUID(k).equals(placed) && !tracking.contains(k)), "Server-only placed ID does not enter the speaker tracking tag");
        var drop = Block.getDrops(r.speaker.getBlockState(),r.level,pos,r.speaker).stream()
            .filter(i->i.is(CustomMusic.SMALL_SPEAKER_ITEM.get())).findFirst().orElseThrow();
        var dropData = drop.get(DataComponents.BLOCK_ENTITY_DATA);
        h.assertTrue(dropData==null || !dropData.copyTag().contains("PlacedOutputId"), "Normal speaker loot contains no private placement ID");
        var legacy = full.copy(); legacy.remove("PlacedOutputId");
        var migrated = new SpeakerEntity(pos,r.speaker.getBlockState()); migrated.loadWithComponents(legacy,r.level.registryAccess());
        var migratedSave = migrated.saveWithoutMetadata(r.level.registryAccess()); var migratedId = migrated.placedOutputId();
        var migratedAgain = new SpeakerEntity(pos,r.speaker.getBlockState());migratedAgain.loadWithComponents(migratedSave,r.level.registryAccess());
        h.assertTrue(migratedId.equals(migratedAgain.placedOutputId()) && !placed.equals(migratedId), "A legacy save without an ID gets one stable identity across another save/load");
        // Vanilla copies BE metadata to an item before placing it. This is a normal inventory placement,
        // not direct NBT mutation of a live target. A copied item's old placement ID must not be reused.
        var stack = new ItemStack(CustomMusic.SMALL_SPEAKER_ITEM.get());
        r.speaker.saveToItem(stack, r.level.registryAccess());
        var portable = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        h.assertTrue(portable != null && !portable.copyTag().contains("PlacedOutputId"),
            "Normal copy-to-item retains machine settings but never the private placed-output ID");
        // A legacy world editor or saved item may already contain a full, older block entity tag.
        // The same ordinary item entry point must ignore its already saved identity on placement.
        BlockItem.setBlockEntityData(stack, r.speaker.getType(), full.copy());
        r.level.removeBlock(pos, false);
        var below = pos.below(); r.level.setBlockAndUpdate(below, Blocks.STONE.defaultBlockState());
        a.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(below.getCenter().add(0,.5,0), Direction.UP, below, false);
        var result = ((BlockItem) stack.getItem()).place(new BlockPlaceContext(a, InteractionHand.MAIN_HAND, stack, hit));
        a.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(result.consumesAction() && r.level.getBlockEntity(pos) instanceof SpeakerEntity, "Actual copied-data BlockItem places a replacement at the original position");
        var replacement = (SpeakerEntity)r.level.getBlockEntity(pos);
        h.assertTrue(!placed.equals(replacement.placedOutputId()), "Replacement gets a new placement ID despite copied item data");
        replacement.enabled = true; r.display.enabled = true;
        MediaNetworks.flush(r.level);
        var changed = change(a, s, Operation.DISABLE, id, "", List.of());
        h.assertTrue(changed != null && changed.result() == Result.PARTIAL && replacement.enabled && !r.display.enabled, "Prior group never affects replacement; display remains an eligible member");
        var unavailable = group(changed, id).members().stream().filter(m -> !handles(changed).contains(m.handle())).toList();
        h.assertTrue(unavailable.size() == 1 && unavailable.getFirst().kind() == Kind.SPEAKER, "Private stale member has no coordinate in offered outputs");
        var forget = change(a, changed, Operation.REMOVE, id, "", List.of(unavailable.getFirst().handle()));
        h.assertTrue(forget.result() == Result.OK && group(forget, id).members().size() == 1, "Owner can explicitly forget stale member without targeting replacement");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void directReachDisconnectedTopologyAndClosedMenusAreRechecked(GameTestHelper h) {
        var r = room(h); var a = new Actor(r.level); open(a, r);
        var s = create(a, r, "Рядом"); var id = s.groups().getFirst().id();
        a.setPos(r.pos.west(6).getCenter());
        h.assertTrue(a.containerMenu.stillValid(a) && !new DisplayMenu(68, a.getInventory(), r.display.getBlockPos()).stillValid(a)
            && new SpeakerMenu(69, a.getInventory(), r.speaker).stillValid(a), "Anchor and speaker remain reachable while the farther display is outside its ordinary menu distance");
        var nearer = change(a, s, Operation.DISABLE, id, "", List.of());
        h.assertTrue(nearer != null && nearer.result() == Result.PARTIAL && !r.speaker.enabled && r.display.enabled, "Apply rechecks direct reach for each member");
        a.setPos(r.pos.getCenter());
        s = read(a, r, 57);
        r.level.removeBlock(r.pos.east(), false);
        long walks = MediaNetworks.traversals(r.level);
        var cut = change(a, s, Operation.ENABLE, id, "", List.of());
        h.assertTrue(cut != null && cut.result() != Result.OK && cut.outputs().isEmpty() && !r.speaker.enabled && r.display.enabled
            && walks == MediaNetworks.traversals(r.level), "Cable edit does not force a topology flush or grant control over unavailable devices");
        r.level.setBlockAndUpdate(r.pos.east(), CustomMusic.MEDIA_CABLE.get().defaultBlockState()); MediaNetworks.flush(r.level);
        var fresh = read(a,r,60);
        a.containerMenu = new ComputerMenu(MENU, a.getInventory(), r.pos);
        var resp = change(a, fresh, Operation.ENABLE, id, "", List.of());
        h.assertTrue((resp == null || resp.result() != Result.OK) && !r.speaker.enabled, "A new menu with the same numerical container ID cannot reuse an earlier dialog");
        var ok = read(a,r,61);
        ok = change(a, ok, Operation.ENABLE, id, "", List.of());
        h.assertTrue(ok.result() == Result.OK && r.speaker.enabled && r.display.enabled, "Fresh dialog acts after the cable is restored");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void normalDisplayAndProjectorCopiesKeepSettingsButNotMembership(GameTestHelper h) {
        var r = room(h);
        var a = new Actor(r.level); open(a,r);
        var pp = r.pos.east().south();
        r.level.setBlockAndUpdate(pp, CustomMusic.PROJECTOR.get().defaultBlockState());
        var projector = (ProjectorEntity)r.level.getBlockEntity(pp);
        MediaNetworks.flush(r.level);
        var before = read(a,r,64);
        var s = change(a,before,Operation.CREATE,null,"Экраны",List.of(handle(before,Kind.DISPLAY),handle(before,Kind.PROJECTOR)));
        var groupId = s.groups().getFirst().id();
        for (DisplayEntity original: List.of(r.display,projector)) {
            original.brightness = 54;
            var pos = original.getBlockPos();
            var block = original.getBlockState().getBlock();
            var drop = Block.getDrops(original.getBlockState(),r.level,pos,original).stream().filter(i->i.is(block.asItem())).findFirst().orElseThrow();
            var dropData=drop.get(DataComponents.BLOCK_ENTITY_DATA);
            h.assertTrue(dropData==null || !dropData.copyTag().contains("Device"), "Ordinary screen/projector loot does not carry its previous placed identity");
            var stack = new ItemStack(block.asItem());
            original.saveToItem(stack,r.level.registryAccess());
            var portable = stack.get(DataComponents.BLOCK_ENTITY_DATA);
            h.assertTrue(portable!=null && !portable.copyTag().contains("Device") && portable.copyTag().getInt("Brightness")==54, "Copying a display or projector keeps settings but not its placed device identity");
            BlockItem.setBlockEntityData(stack, original.getType(), original.saveWithoutMetadata(r.level.registryAccess()));
            r.level.removeBlock(pos,false);
            var below=pos.below();r.level.setBlockAndUpdate(below,Blocks.STONE.defaultBlockState());
            a.setItemInHand(InteractionHand.MAIN_HAND,stack);
            var hit=new BlockHitResult(below.getCenter().add(0,.5,0),Direction.UP,below,false);
            var result=((BlockItem)stack.getItem()).place(new BlockPlaceContext(a,InteractionHand.MAIN_HAND,stack,hit));
            a.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertTrue(result.consumesAction() && r.level.getBlockEntity(pos) instanceof DisplayEntity, "Placed actual copied display/projector item");
            var placed=(DisplayEntity)r.level.getBlockEntity(pos);
            h.assertTrue(!original.id.equals(placed.id) && placed.brightness==54, "Replacing a display or projector preserves copied presentation settings, not its identity");
            var first=placed.id;
            block.setPlacedBy(r.level,pos,placed.getBlockState(),null,ItemStack.EMPTY);
            h.assertTrue(!first.equals(placed.id), "Native placement hook also creates a fresh ID when the placer is not a player");
            placed.enabled=true;
        }
        MediaNetworks.flush(r.level);
        var next=change(a,s,Operation.DISABLE,groupId,"",List.of());
        h.assertTrue(next.result()==Result.UNAVAILABLE
            && ((DisplayEntity)r.level.getBlockEntity(r.display.getBlockPos())).enabled
            && ((ProjectorEntity)r.level.getBlockEntity(pp)).enabled, "The old screen group cannot switch replacement screens at the same positions");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void normalRefreshAndLateDialogResponsesCannotRepeatAnEdit(GameTestHelper h) {
        var r=room(h);var a=new Actor(r.level);open(a,r);
        var first=read(a,r,86);var second=read(a,r,87);
        h.assertTrue(second.token()!=first.token() && first.revision()==second.revision(),"Two real map refreshes return independent snapshots without changing the ledger");
        var late=change(a,first,Operation.CREATE,null,"Старое окно",List.of());
        h.assertTrue(late!=null && late.result()==Result.STALE && late.groups().isEmpty(),"A delayed click from the superseded dialog does not apply");
        var req=command(late,Operation.CREATE,null,"Клуб",List.of(handle(late,Kind.SPEAKER)));
        var once=NamedOutputGroupNetwork.apply(a,req);
        h.assertTrue(once.result()==Result.OK && once.groups().size()==1,"Explicit fresh save applies exactly once");
        var twice=NamedOutputGroupNetwork.apply(a,req);
        h.assertTrue(twice.result()==Result.STALE && twice.groups().equals(once.groups()) && twice.revision()==once.revision(),"A duplicate delivery never creates a second copy");
        a.setPos(r.pos.west(10).getCenter());
        h.assertTrue(read(a,r,88)==null,"Leaving the computer's ordinary interaction range closes its data surface");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void ordinaryComputerPowerCycleInvalidatesEveryPriorGroupDialog(GameTestHelper h) {
        var r=room(h);
        var a=new Actor(r.level);var b=new Actor(r.level);var c=new Actor(r.level);
        open(a,r);open(b,r);open(c,r);
        var active=create(a,r,"Активная");var dormant=create(c,r,"Фоновая");
        var aid=active.groups().getFirst().id();var cid=dormant.groups().getFirst().id();
        var originalA=NamedOutputGroupStore.read(a);var originalC=NamedOutputGroupStore.read(c);
        r.speaker.enabled=true;r.display.enabled=true;
        h.assertTrue(r.pc.powered && b.containerMenu.clickMenuButton(b,0) && !r.pc.powered,
            "A second participant powers the actual same computer off through its ordinary menu");
        h.assertTrue(a.containerMenu.stillValid(a) && c.containerMenu.stillValid(c),"Both earlier menus still address the unchanged physical computer");
        var blocked=change(a,active,Operation.DISABLE,aid,"",List.of());
        h.assertTrue(blocked==null && r.speaker.enabled && r.display.enabled,
            "An already-open group dialog cannot control devices while the computer is powered off");
        h.assertTrue(read(a,r,90)==null, "A powered-off computer offers no group snapshot");
        h.assertTrue(originalA.equals(NamedOutputGroupStore.read(a))&&originalC.equals(NamedOutputGroupStore.read(c)),
            "Powering off and denied controls preserve both personal group ledgers");
        h.assertTrue(b.containerMenu.clickMenuButton(b,0) && r.pc.powered, "Normal menu restores power");
        // C made no request while power was off: invalidation cannot rely on encountering the stale dialog.
        var oldDormant=change(c,dormant,Operation.RENAME,cid,"Старое окно",List.of());
        h.assertTrue((oldDormant==null||oldDormant.result()==Result.STALE) && originalC.equals(NamedOutputGroupStore.read(c)),
            "A group dialog open on another player's menu is stale across an entire power cycle, even with no intermediate requests");
        var oldActive=change(a,active,Operation.DISABLE,aid,"",List.of());
        h.assertTrue((oldActive==null||oldActive.result()==Result.STALE) && r.speaker.enabled && r.display.enabled && originalA.equals(NamedOutputGroupStore.read(a)),
            "Restoring power cannot re-authorize the original pre-power-off action");
        var beforeReopen=read(a,r,91);
        h.assertTrue(beforeReopen!=null&&beforeReopen.result()==Result.READY,"Opening the view afresh on restored computer works");
        open(a,r);
        var priorMenu=change(a,beforeReopen,Operation.DISABLE,aid,"",List.of());
        h.assertTrue((priorMenu==null||priorMenu.result()==Result.STALE)&&r.speaker.enabled&&r.display.enabled,
            "Reopening the physical computer menu invalidates an older dialog even after power has returned");
        var fresh=read(a,r,92);
        var off=change(a,fresh,Operation.DISABLE,aid,"",List.of());
        h.assertTrue(off!=null&&off.result()==Result.OK&&!r.speaker.enabled&&!r.display.enabled
            &&originalA.equals(NamedOutputGroupStore.read(a)), "Fresh authenticated query restores control without changing the saved group");
        h.succeed();
    }

    @GameTest(template="test_empty", batch="named_output_groups")
    public static void normalPlayerSaveCloneAndNativeSnapshotCodecPreservePrivateGroups(GameTestHelper h) {
        var r = room(h); var a = new Actor(r.level); open(a, r);
        var s = create(a, r, "Кинозал"); var id = s.groups().getFirst().id();
        var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), r.level.registryAccess());
        try {
            Snapshot.CODEC.encode(buf,s);
            h.assertTrue(Snapshot.CODEC.decode(buf).equals(s) && buf.readableBytes() == 0, "Canonical private snapshot codec round trip");
        } finally { buf.release(); }
        var nbt = a.saveWithoutId(new CompoundTag());
        var loaded = new Actor(r.level,a.getUUID()); loaded.load(nbt.copy()); open(loaded,r);
        var view = read(loaded,r,70);
        h.assertTrue(view.groups().size()==1 && group(view,id).name().equals("Кинозал") && group(view,id).members().size()==2, "Actual player's save/load preserves group identity/name/membership");
        for (boolean died: new boolean[] {true,false}) {
            var next = new Actor(r.level,a.getUUID());
            NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(next,a,died)); open(next,r);
            var cloned = read(next,r,71);
            h.assertTrue(cloned.groups().size()==1 && group(cloned,id).members().size()==2, "Native player clone event restores personal groups: death=" + died);
        }
        var unknown = new CompoundTag(); unknown.putInt("schema",999); unknown.putString("unrecognized","preserve");
        loaded.getPersistentData().put(NamedOutputGroupStore.KEY,unknown.copy());
        var invalid = read(loaded,r,72);
        h.assertTrue(invalid != null && invalid.result()==Result.UNAVAILABLE && invalid.groups().isEmpty()
            && unknown.equals(loaded.getPersistentData().get(NamedOutputGroupStore.KEY)), "Unknown personal schema stays unchanged and explicitly unavailable");
        h.succeed();
    }
}
