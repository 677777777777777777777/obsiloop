package pl.obsiloop;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import java.net.URI;
import java.net.http.*;
import java.util.*;

public class Bot {
    public boolean enabled;
    private Vec3d look;
    private long lastFrame;
    private int wait, noObsidian, homeTimer = -1, exitTicks, stuck;
    private BlockPos anchor, current;
    private Vec3d exit;
    private boolean eating, noSteakWarned;
    private int walkTicks, sellStep, sellPause, before = -1, loops;
    private Object goal;
    private final Set<Integer> badDrops = new HashSet<>();
    private final Set<BlockPos> skipped = new HashSet<>();
    private World lastWorld;
    private final Set<Integer> warned = new HashSet<>();

    public void toggle(MinecraftClient mc) {
        enabled = !enabled;
        look = null;
        homeTimer = -1;
        noObsidian = wait = 0;
        anchor = null;
        eating = false;
        sellPause = 0;
        before = -1;
        lastWorld = mc.world;
        release(mc);
        say(mc, enabled ? "start" : "stop");
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return;
        checkDurability(mc);
        if (!enabled) return;
        release(mc);
        look = null;
        if (mc.world != lastWorld) { lastWorld = mc.world; homeTimer = -1; noObsidian = 0; anchor = null; wait = 40; }
        if (wait > 0) { wait--; return; }
        boolean nether = mc.world.getRegistryKey() == World.NETHER;
        if (nether) mc.options.sneakKey.setPressed(true); // kucanie = nie spadnie z krawedzi
        if (nether && homeTimer < 0 && (p.isInLava() || p.isOnFire())) {
            ntfy("Lawa / ogien! Uciekam na home");
            goHome(mc);
        }
        if (sellPause > 0) sellPause--;
        if (mc.currentScreen == null && eat(mc)) return;
        if (homeTimer >= 0) { homeMenu(mc); return; }
        if (mc.currentScreen != null) return;
        if (sell(mc)) return;
        if (mc.world.getRegistryKey() == World.NETHER) mine(mc);
        else enterPortal(mc);
    }

    private void enterPortal(MinecraftClient mc) {
        if (mc.world.getBlockState(mc.player.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) return; // stoi i czeka
        BlockPos portal = nearest(mc, 20, pos -> mc.world.getBlockState(pos).isOf(Blocks.NETHER_PORTAL));
        if (portal == null) return;
        Vec3d c = Vec3d.ofCenter(portal);
        look = new Vec3d(c.x, mc.player.getEyeY(), c.z);
        walk(mc);
    }

    /** Je steaka przy malym glodzie (<= 7 udek) albo malym HP (<= 6 serc). */
    private boolean eat(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        int food = p.getHungerManager().getFoodLevel();
        boolean need = food <= 14 || (p.getHealth() <= 12 && food < 20);
        if (!need) { eating = false; return false; }
        for (int i = 0; i < 9; i++) {
            if (!p.getInventory().getStack(i).isOf(Items.COOKED_BEEF)) continue;
            p.getInventory().selectedSlot = i;
            mc.options.useKey.setPressed(true);
            eating = true;
            noSteakWarned = false;
            return true;
        }
        if (!noSteakWarned) {
            noSteakWarned = true;
            say(mc, "brak steakow w pasku!");
            ntfy("Skonczyly sie steaki!");
        }
        return false;
    }

    /** Po wejsciu do netheru: zapamietaj portal i wyznacz punkt 2 kratki przed nim. */
    private void arrive(MinecraftClient mc) {
        BlockPos portal = nearest(mc, 4, pos -> mc.world.getBlockState(pos).isOf(Blocks.NETHER_PORTAL));
        anchor = portal != null ? portal : mc.player.getBlockPos();
        exit = null;
        exitTicks = stuck = 0;
        current = null;
        skipped.clear();
        badDrops.clear();
        loops++;
        if (portal == null) return;
        Direction.Axis axis = mc.world.getBlockState(portal).get(Properties.HORIZONTAL_AXIS);
        Vec3d side = axis == Direction.Axis.X ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
        if (mc.player.getRotationVector().dotProduct(side) < 0) side = side.multiply(-1);
        if (mc.world.getBlockState(BlockPos.ofFloored(Vec3d.ofCenter(anchor).add(side.multiply(2)).add(0, -1.5, 0))).isAir())
            side = side.multiply(-1);
        Vec3d pos = mc.player.getPos();
        exit = axis == Direction.Axis.X
                ? new Vec3d(pos.x, pos.y, anchor.getZ() + 0.5 + side.z * 2)
                : new Vec3d(anchor.getX() + 0.5 + side.x * 2, pos.y, pos.z);
    }

    private void mine(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (anchor == null) arrive(mc);
        if (exit != null) {
            if (Math.hypot(exit.x - p.getX(), exit.z - p.getZ()) > 0.35 && ++exitTicks < 80) {
                look = new Vec3d(exit.x, p.getEyeY(), exit.z);
                walk(mc);
                return;
            }
            exit = null;
        }
        // caly obsydian w promieniu 5 od portalu (rama tez), od gory
        BlockPos target = null, far = null;
        Vec3d aim = null;
        for (BlockPos it : BlockPos.iterate(anchor.add(-5, -2, -5), anchor.add(5, 5, 5))) {
            if (!mc.world.getBlockState(it).isOf(Blocks.OBSIDIAN) || skipped.contains(it) || !safeToMine(mc, it)) continue;
            BlockPos pos = it.toImmutable();
            Vec3d point = p.getEyePos().distanceTo(Vec3d.ofCenter(pos)) < 5 ? visiblePoint(mc, pos) : null;
            if (point != null && p.getEyePos().distanceTo(point) < 4.4) {
                if (target == null || pos.equals(current) || (!target.equals(current) && pos.getY() > target.getY())) {
                    target = pos;
                    aim = point;
                }
            } else if (far == null || pos.getSquaredDistance(p.getBlockPos()) < far.getSquaredDistance(p.getBlockPos())) {
                far = pos;
            }
        }
        if (target != null) {
            stuck = target.equals(current) ? stuck + 1 : 0;
            current = target;
            if (stuck > 400) skipped.add(target);
            noObsidian = 0;
            look = aim;
            for (int i = 0; i < 9; i++) {
                if (p.getInventory().getStack(i).isIn(ItemTags.PICKAXES)) { p.getInventory().selectedSlot = i; break; }
            }
            if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getBlockPos().equals(target)) {
                mc.options.attackKey.setPressed(true);
                if (Config.effects) {
                    var rnd = mc.world.random;
                    mc.world.addParticle(ParticleTypes.END_ROD, target.getX() + rnd.nextDouble() * 1.2 - 0.1,
                            target.getY() + rnd.nextDouble() * 1.2 - 0.1, target.getZ() + rnd.nextDouble() * 1.2 - 0.1, 0, 0.02, 0);
                }
            }
            return;
        }
        // tylko dropy na tym samym poziomie - w dol nie schodzi
        ItemEntity drop = null;
        for (ItemEntity e : mc.world.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(7, 3, 7),
                x -> x.getStack().isOf(Items.OBSIDIAN) && !badDrops.contains(x.getId())))
            if (e.getY() > p.getY() - 0.7 && (drop == null || p.squaredDistanceTo(e) < p.squaredDistanceTo(drop))) drop = e;
        Object next = drop != null ? drop : far;
        if (next == null) {
            if (++noObsidian > 10) goHome(mc); // pol sekundy i od razu do domu
            return;
        }
        noObsidian = 0;
        if (!next.equals(goal)) { goal = next; walkTicks = 0; }
        look = drop != null ? drop.getPos().add(0, 0.5, 0) : Vec3d.ofCenter(far);
        if (!walk(mc) || ++walkTicks > 50) { // krawedz, lawa albo utknal
            if (drop != null) badDrops.add(drop.getId());
            else skipped.add(far);
        }
    }

    private boolean safeToMine(MinecraftClient mc, BlockPos pos) {
        for (Direction d : Direction.values())
            if (mc.world.getFluidState(pos.offset(d)).isIn(FluidTags.LAVA)) return false;
        ClientPlayerEntity p = mc.player;
        boolean underFeet = pos.getY() == MathHelper.floor(p.getY() - 0.1)
                && Math.abs(pos.getX() + 0.5 - p.getX()) < 0.85 && Math.abs(pos.getZ() + 0.5 - p.getZ()) < 0.85;
        return !underFeet;
    }

    private void goHome(MinecraftClient mc) {
        mc.player.networkHandler.sendChatCommand("home");
        homeTimer = 0;
        noObsidian = 0;
    }

    private int countObsidian(ClientPlayerEntity p) {
        int n = 0;
        for (int i = 0; i < 36; i++)
            if (p.getInventory().getStack(i).isOf(Items.OBSIDIAN)) n += p.getInventory().getStack(i).getCount();
        return n;
    }

    /** Bierze obsydian (takze ze srodka ekwipunku) do reki i wpisuje /wystaw ilosc cena. */
    private boolean sell(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (before >= 0 && sellPause == 0) { // sprawdz, czy sprzedaz przeszla
            if (countObsidian(p) >= before) {
                sellPause = 1200;
                say(mc, "/wystaw nie zadzialalo, sprobuje za minute");
                ntfy("Nie udalo sie wystawic obsydianu");
            }
            before = -1;
        }
        if (!Config.sellOn || Config.price.isEmpty() || !Config.amount.matches("\\d{1,2}")) return false;
        int amount = Math.min(64, Integer.parseInt(Config.amount));
        if (before >= 0) return true; // czeka na serwer
        if (sellPause > 0 || amount < 1 || countObsidian(p) < amount
                || mc.world.getBlockState(p.getBlockPos()).isOf(Blocks.NETHER_PORTAL)
                || p.currentScreenHandler != p.playerScreenHandler) return false;
        if (++sellStep % 6 != 0) return true;
        var inv = p.getInventory();
        int hand = -1, big = -1;
        for (int i = 8; i >= 0; i--) {
            ItemStack s = inv.getStack(i);
            if (s.isEmpty() || (!s.isDamageable() && !s.isOf(Items.COOKED_BEEF))) hand = i;
        }
        for (int i = 0; i < 9; i++) if (inv.getStack(i).isOf(Items.OBSIDIAN)) hand = i;
        for (int i = 0; i < 36; i++)
            if (inv.getStack(i).isOf(Items.OBSIDIAN) && (big < 0 || inv.getStack(i).getCount() > inv.getStack(big).getCount())) big = i;
        if (hand < 0) return false;
        inv.selectedSlot = hand;
        int sync = p.playerScreenHandler.syncId;
        ItemStack held = inv.getStack(hand);
        if (!held.isOf(Items.OBSIDIAN) || held.getCount() < inv.getStack(big).getCount()) {
            mc.interactionManager.clickSlot(sync, big < 9 ? big + 36 : big, hand, SlotActionType.SWAP, p);
        } else if (held.getCount() < amount) { // dolacz drugi stack
            for (int i = 0; i < 36; i++) {
                if (i == hand || !inv.getStack(i).isOf(Items.OBSIDIAN)) continue;
                for (int slot : new int[]{i < 9 ? i + 36 : i, hand + 36, i < 9 ? i + 36 : i})
                    mc.interactionManager.clickSlot(sync, slot, 0, SlotActionType.PICKUP, p);
                break;
            }
        } else {
            before = countObsidian(p);
            p.networkHandler.sendChatCommand("wystaw " + amount + " " + Config.price);
            sellPause = 40;
        }
        return true;
    }

    public void hud(DrawContext c, MinecraftClient mc) {
        if (!enabled || mc.player == null || mc.currentScreen != null) return;
        float s = (float) mc.getWindow().getScaleFactor();
        GlassScreen.smooth(c, s, 6, 6, 132, 44, 9, 0xB0303A4C, 0xB0171C26, false);
        GlassScreen.smooth(c, s, 6, 6, 132, 44, 9, 0x90FFFFFF, 0x30FFFFFF, true);
        String state = homeTimer >= 0 ? "Wraca na home" : before >= 0 ? "Sprzedaje"
                : mc.world.getRegistryKey() == World.NETHER ? "Kopie obsydian" : "Idzie do portalu";
        c.drawText(mc.textRenderer, Text.literal(state).setStyle(GlassScreen.FONT), 14, 12, -1, true);
        c.drawText(mc.textRenderer, Text.literal("Obsydian: " + countObsidian(mc.player) + "   Kursy: " + loops)
                .setStyle(GlassScreen.FONT), 14, 26, 0xFFC8D2E0, true);
        int stage = mc.interactionManager.getBlockBreakingProgress();
        GlassScreen.smooth(c, s, 14, 41, 116, 4, 2, 0x50FFFFFF, 0x50FFFFFF, false);
        if (stage > 0) GlassScreen.smooth(c, s, 14, 41, stage * 116 / 10, 4, 2, 0xFF6EA8FF, 0xFFB58CFF, false);
    }

    private void homeMenu(MinecraftClient mc) {
        homeTimer++;
        if (homeTimer > 5 && homeTimer % 4 == 0 && mc.currentScreen instanceof HandledScreen<?> screen) {
            for (Slot s : screen.getScreenHandler().slots) {
                if (s.inventory != mc.player.getInventory() && s.getStack().isOf(Items.OBSIDIAN)) {
                    mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, s.id, 0, SlotActionType.PICKUP, mc.player);
                    homeTimer = 100; // czekaj na teleport
                    return;
                }
            }
        }
        // teleport w obrebie tego samego swiata nie zmienia mc.world
        if (homeTimer > 160) {
            homeTimer = -1;
            if (mc.currentScreen != null) mc.player.closeHandledScreen();
        }
    }

    private BlockPos nearest(MinecraftClient mc, int r, java.util.function.Predicate<BlockPos> test) {
        BlockPos o = mc.player.getBlockPos(), best = null;
        for (BlockPos pos : BlockPos.iterate(o.add(-r, -2, -r), o.add(r, 4, r)))
            if (test.test(pos) && (best == null || pos.getSquaredDistance(o) < best.getSquaredDistance(o)))
                best = pos.toImmutable();
        return best;
    }

    /** Punkt bloku, ktory widac z oczu (srodek albo ktoras sciana), null gdy zasloniety. */
    private Vec3d visiblePoint(MinecraftClient mc, BlockPos pos) {
        Vec3d c = Vec3d.ofCenter(pos);
        for (Direction d : new Direction[]{null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Vec3d point = d == null ? c : c.add(d.getOffsetX() * 0.45, d.getOffsetY() * 0.45, d.getOffsetZ() * 0.45);
            BlockHitResult h = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), point,
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            if (h.getType() == HitResult.Type.BLOCK && h.getBlockPos().equals(pos)) return point;
        }
        return null;
    }

    /** false = przed nim krawedz albo lawa, wiec stoi. */
    private boolean walk(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        Vec3d d = look.subtract(p.getPos());
        float want = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        if (Math.abs(MathHelper.wrapDegrees(want - p.getYaw())) > 25) return true; // najpierw sie obroc
        Vec3d dir = new Vec3d(d.x, 0, d.z).normalize();
        for (double dist : new double[]{0.45, 0.9}) {
            BlockPos ahead = BlockPos.ofFloored(p.getPos().add(dir.multiply(dist)));
            for (BlockPos n : BlockPos.iterate(ahead.add(-1, -1, -1), ahead.add(1, 1, 1)))
                if (mc.world.getFluidState(n).isIn(FluidTags.LAVA)) return false;
            if (!solid(mc, ahead) && !solid(mc, ahead.down())) return false; // bez schodzenia w dol
        }
        mc.options.forwardKey.setPressed(true);
        if (p.horizontalCollision) mc.options.jumpKey.setPressed(true);
        return true;
    }

    private boolean solid(MinecraftClient mc, BlockPos pos) {
        return !mc.world.getBlockState(pos).getCollisionShape(mc.world, pos).isEmpty();
    }

    /** Plynna kamera - liczona co klatke. */
    public void frame(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrame) / 1e9f, 0.05f);
        lastFrame = now;
        if (!enabled || look == null || mc.player == null || mc.currentScreen != null) return;
        Vec3d d = look.subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        float k = Config.smooth ? 1 - (float) Math.exp(-9 * dt) : 1;
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * k);
        mc.player.setPitch(mc.player.getPitch() + (pitch - mc.player.getPitch()) * k);
    }

    private void checkDurability(MinecraftClient mc) {
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            boolean tool = s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.PICKAXES);
            int left = s.getMaxDamage() - s.getDamage();
            if (!tool || !s.isDamageable() || left > 10) { warned.remove(i); continue; }
            if (!warned.add(i)) continue;
            String msg = s.getName().getString() + ": zostalo " + left + " uzyc!";
            say(mc, msg);
            ntfy(msg);
            if (enabled && Config.stopOnLow) toggle(mc);
        }
    }

    public static void ntfy(String msg) {
        if (!Config.notify || !Config.topic.matches("[A-Za-z0-9_-]{1,64}")) return;
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://ntfy.sh/" + Config.topic))
                .header("Title", "ObsiLoop").POST(HttpRequest.BodyPublishers.ofString(msg)).build();
        HttpClient.newHttpClient().sendAsync(req, HttpResponse.BodyHandlers.discarding());
    }

    private void release(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.attackKey.setPressed(false);
        mc.options.useKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
    }

    private void say(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("§bObsiLoop: §f" + s), false);
    }
}
