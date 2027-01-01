package collectionlog.itembox;

import collectionlog.itembox.PrizeTable.TierSettings;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The "colour climb": a floating box pulses through the tiers, stops at the one that was won, and
 * opens to show the prize. Only for show: it doesn't know how prizes are given.
 */
final class OpeningAnimation {
    private static final String TAG = "collectionlog_item_box";
    private static final String MODEL_NAMESPACE = "item_box";
    private static final String JACKPOT = "jackpot";
    private static final String COMMON = "common";
    private static final Map<String, String> TIER_COLOURS = Map.of(
            COMMON, "#dfe3f0",
            "uncommon", "#5fe06a",
            "rare", "#4aa8ff",
            "very_rare", "#c45cff",
            JACKPOT, "#ffc62e");
    private static final String OTHER_COLOUR = "#ffffff";

    private static final double DISTANCE = 3.2;
    private static final double MIN_DISTANCE = 1.2;
    private static final double WALL_GAP = 0.6;
    private static final double HEIGHT = 1.35;
    private static final double MAX_PLAYER_DISTANCE = 16;

    private static final int TICKS_PER_CHANGE = 2;
    private static final int GROW_TICKS = 10;
    private static final int RING_TICKS = 9;
    private static final double TURN_PER_TICK = 0.06;
    private static final double MAX_SHAKE = 0.12;
    private static final int TICKS_PER_BOB = 60;
    private static final float[] PULSE_PITCHES = {0.75f, 0.89f, 1.06f, 1.26f, 1.5f};
    /** Ticks after opening, from left to right. */
    private static final int[] BURSTS = {14, 26, 38};
    /** A display with no size at all can't be drawn. */
    private static final float SMALLEST = 0.001f;

    private final Plugin plugin;
    private final UUID playerId;
    private final WonPrize prize;
    private final List<TierSettings> climb;
    private final OpeningTimeline timeline;
    private final boolean jackpot;
    private final Location centre;
    private final Vector right;
    private final double groundY;
    private final Consumer<Boolean> onEnd;

    private final List<Display> displays = new ArrayList<>();
    private ItemDisplay box;
    private ItemDisplay glow;
    private ItemDisplay ring;
    private ItemDisplay prizeItem;
    private ItemDisplay beam;
    private TextDisplay text;
    private BukkitTask task;
    private int tick;
    private int pulse = -1;
    private int pulseTick;

    private OpeningAnimation(Plugin plugin, Player player, WonPrize prize, List<TierSettings> climb,
                             Vector forward, double distance, Consumer<Boolean> onEnd) {
        this.plugin = plugin;
        this.playerId = player.getUniqueId();
        this.prize = prize;
        this.climb = climb;
        this.jackpot = climb.getLast().key().equals(JACKPOT);
        this.timeline = new OpeningTimeline(climb.size(), jackpot);
        this.onEnd = onEnd;

        Location feet = player.getLocation();
        this.groundY = feet.getY();
        this.right = new Vector(-forward.getZ(), 0, forward.getX());
        this.centre = new Location(player.getWorld(), feet.getX() + forward.getX() * distance,
                groundY + HEIGHT, feet.getZ() + forward.getZ() * distance);
    }

    /**
     * @param climb the tiers to pulse through, ending with the one that was won
     * @param onEnd called once when the animation ends by itself: true if it played to the end, false
     *              if it was cut short. Not called after {@link #stop}
     * @return the running animation, or null if there is no room or it couldn't start
     */
    static OpeningAnimation start(Plugin plugin, Player player, WonPrize prize, List<TierSettings> climb,
                                  Consumer<Boolean> onEnd) {
        OpeningAnimation animation = null;
        try {
            double yaw = Math.toRadians(player.getLocation().getYaw());
            Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            double distance = findDistance(player, forward);
            if (distance < MIN_DISTANCE) {
                return null;
            }
            animation = new OpeningAnimation(plugin, player, prize, climb, forward, distance, onEnd);
            animation.begin();
            return animation;
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "Could not start an item box animation", e);
            if (animation != null) {
                animation.stop();
            }
            return null;
        }
    }

    /** @return how far away the box can float without touching a wall */
    private static double findDistance(Player player, Vector forward) {
        Location start = player.getLocation().add(0, HEIGHT, 0);
        RayTraceResult wall = player.getWorld().rayTraceBlocks(start, forward, DISTANCE + WALL_GAP,
                FluidCollisionMode.NEVER, true);
        return wall == null ? DISTANCE : Math.min(DISTANCE, wall.getHitPosition().distance(start.toVector()) - WALL_GAP);
    }

    /** Removes everything, without calling onEnd. */
    void stop() {
        if (task != null) {
            task.cancel();
        }
        for (Display display : displays) {
            try {
                display.remove();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Could not remove an item box display", e);
            }
        }
        displays.clear();
    }

    private void begin() {
        box = spawnItem(centre, createPicture("box"), Display.Billboard.FIXED);
        draw();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    private void tick() {
        boolean playedToTheEnd = false;
        try {
            tick++;
            if (isPlayerNear()) {
                update();
                if (tick < timeline.endsAt()) {
                    return;
                }
                playedToTheEnd = true;
            }
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "An item box animation failed", e);
        }
        stop();
        onEnd.accept(playedToTheEnd);
    }

    private boolean isPlayerNear() {
        Player player = plugin.getServer().getPlayer(playerId);
        return player != null && player.getWorld().equals(centre.getWorld())
                && player.getLocation().distanceSquared(centre) <= MAX_PLAYER_DISTANCE * MAX_PLAYER_DISTANCE;
    }

    private void update() {
        int newPulse = timeline.pulseNumberAt(tick);
        boolean opens = tick == timeline.opensAt();
        if (newPulse >= 0) {
            pulse(newPulse);
        }
        if (opens) {
            open();
        }
        if (ring != null && tick - pulseTick >= RING_TICKS) {
            ring = remove(ring);
        }
        if (jackpot) {
            burst(tick - timeline.opensAt());
        }
        if (tick % TICKS_PER_CHANGE == 0 || newPulse >= 0 || opens) {
            draw();
        }
        if (tick == timeline.endsAt()) {
            playSound(Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        }
    }

    private void pulse(int number) {
        pulse = number;
        pulseTick = tick;
        String key = climb.get(number).key();
        boolean hasPictures = TIER_COLOURS.containsKey(key);
        String pictures = hasPictures ? key : COMMON;

        box.setItemStack(createPicture(hasPictures ? "box_" + key : "box"));
        if (glow == null) {
            glow = spawnItem(centre, createPicture("glow_" + pictures), Display.Billboard.CENTER);
        } else {
            glow.setItemStack(createPicture("glow_" + pictures));
        }
        ring = spawnItem(centre, createPicture("ring_" + pictures), Display.Billboard.FIXED);

        playSound(Sound.BLOCK_NOTE_BLOCK_PLING, 1f, PULSE_PITCHES[Math.min(number, PULSE_PITCHES.length - 1)]);
        playSound(Sound.BLOCK_VAULT_INSERT_ITEM, 0.7f, Math.min(2f, 0.9f + 0.15f * number));
    }

    private void open() {
        box = remove(box);
        ring = remove(ring);
        prizeItem = spawnItem(centre, new ItemStack(Material.valueOf(prize.item())), Display.Billboard.FIXED);
        text = spawn(centre.clone().add(0, jackpot ? 1.0 : 0.6, 0), TextDisplay.class, Display.Billboard.CENTER);
        text.setText("§f" + prize.describe() + "\n" + getColour() + (jackpot ? "§lJACKPOT!" : prize.tierName()));
        if (jackpot) {
            Location ground = centre.clone();
            ground.setY(groundY);
            beam = spawnItem(ground, createPicture("beam_" + JACKPOT), Display.Billboard.VERTICAL);
            playSound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }

        spawnParticles(centre, jackpot ? 60 : 10);
        playSound(Sound.BLOCK_VAULT_OPEN_SHUTTER, 1f, 1f);
        playSound(Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, jackpot ? 1f : 0.5f, 1f);
    }

    /** Particles only: real rockets hurt players. */
    private void burst(int ticksSinceOpening) {
        for (int i = 0; i < BURSTS.length; i++) {
            if (BURSTS[i] == ticksSinceOpening) {
                int side = i - 1;
                Location place = centre.clone().add(right.clone().multiply(side * 1.5)).add(0, side == 0 ? 2.6 : 2.0, 0);
                spawnParticles(place, 70);
            }
        }
    }

    // ── Drawing ───────────────────────────────────────────────────────────────

    private void draw() {
        double sincePulse = (tick - pulseTick) / 20.0;
        double flight = timeline.flightAt(tick);
        double fade = 1 - flight;
        Quaternionf turn = new Quaternionf().rotateY((float) (TURN_PER_TICK * tick));

        if (box != null) {
            drawBox(sincePulse);
        }
        if (glow != null) {
            double rest = 2.6 + 0.4 * pulse;
            double size = rest + Math.max(0, 4.2 - rest) * Math.exp(-7 * sincePulse);
            if (box != null) {
                size += timeline.shakeAt(tick);
            }
            // Behind the prize, or it would hide it
            transform(glow, new Vector3f(0, 0, -0.7f), new Quaternionf(), size * fade, size * fade);
        }
        if (ring != null) {
            double size = 0.8 + (4.5 - 0.8) * Math.min(1.0, (double) (tick - pulseTick) / RING_TICKS);
            transform(ring, new Vector3f(), new Quaternionf().rotateX((float) (-Math.PI / 2)), size, size);
        }
        if (prizeItem != null) {
            double size = (jackpot ? 0.95 : 0.65) * fade;
            transform(prizeItem, getWayToPlayer().mul((float) flight), turn, size, size);
        }
        if (text != null) {
            double size = (jackpot ? 1.6 : 1.0) * fade;
            transform(text, new Vector3f(), new Quaternionf(), size, size);
        }
        if (beam != null) {
            // Its middle is half its height above the ground, and it is behind the prize too
            transform(beam, new Vector3f(0, 4.5f, -0.9f), new Quaternionf(), 1.1 * fade, 9);
        }
    }

    private void drawBox(double sincePulse) {
        double size = (0.8 + 0.04 * Math.max(0, pulse)) * Math.min(1.0, (double) tick / GROW_TICKS);
        double stretch = pulse < 0 ? 1 : 1 + 0.3 * Math.exp(-7 * sincePulse) * Math.cos(22 * sincePulse);
        double side = tick / TICKS_PER_CHANGE % 2 == 0 ? 1 : -1;
        double shake = MAX_SHAKE * timeline.shakeAt(tick) * side;
        double bob = 0.05 * Math.sin(2 * Math.PI * tick / TICKS_PER_BOB);
        transform(box, new Vector3f(0, (float) bob, 0),
                new Quaternionf().rotateZ((float) shake).rotateY((float) (TURN_PER_TICK * tick)),
                size / Math.sqrt(stretch), size * stretch);
    }

    /** @return from the prize to the middle of the player's body */
    private Vector3f getWayToPlayer() {
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            return new Vector3f();
        }
        Location target = player.getLocation().add(0, 1, 0);
        return new Vector3f((float) (target.getX() - centre.getX()), (float) (target.getY() - centre.getY()),
                (float) (target.getZ() - centre.getZ()));
    }

    private static void transform(Display display, Vector3f move, Quaternionf rotation, double width, double height) {
        Vector3f scale = new Vector3f(Math.max(SMALLEST, (float) width), Math.max(SMALLEST, (float) height),
                Math.max(SMALLEST, (float) width));
        display.setInterpolationDelay(0); // Starts moving to the new shape now
        display.setTransformation(new Transformation(move, rotation, scale, new Quaternionf()));
    }

    // ── Displays ──────────────────────────────────────────────────────────────

    private ItemDisplay spawnItem(Location location, ItemStack item, Display.Billboard billboard) {
        ItemDisplay display = spawn(location, ItemDisplay.class, billboard);
        display.setItemStack(item);
        return display;
    }

    private <T extends Display> T spawn(Location location, Class<T> type, Display.Billboard billboard) {
        T display = location.getWorld().spawn(location, type, spawned -> {
            spawned.setPersistent(false);
            spawned.addScoreboardTag(TAG);
            spawned.setBrightness(new Display.Brightness(15, 15));
            spawned.setBillboard(billboard);
            spawned.setInterpolationDuration(TICKS_PER_CHANGE);
            // Invisible until it is drawn for the first time, later in this tick
            transform(spawned, new Vector3f(), new Quaternionf(), 0, 0);
        });
        displays.add(display);
        return display;
    }

    /** @return null, to forget the display with */
    private ItemDisplay remove(ItemDisplay display) {
        if (display != null) {
            display.remove();
            displays.remove(display);
        }
        return null;
    }

    private static ItemStack createPicture(String name) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey(MODEL_NAMESPACE, name));
        item.setItemMeta(meta);
        return item;
    }

    private String getColour() {
        return ChatColor.of(TIER_COLOURS.getOrDefault(climb.getLast().key(), OTHER_COLOUR)).toString();
    }

    private void spawnParticles(Location location, int count) {
        World world = location.getWorld();
        world.spawnParticle(Particle.FIREWORK, location, count, 0.1, 0.1, 0.1, 0.15);
    }

    private void playSound(Sound sound, float volume, float pitch) {
        centre.getWorld().playSound(centre, sound, volume, pitch);
    }
}
