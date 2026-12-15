package com.anomaly;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Visual and audio effects for AnomalySMP.
 *
 * Everything in here is cosmetic: nothing in this class changes damage, cooldowns, velocity,
 * blocks or saved data. All effects respect settings.effects.particles-enabled and
 * settings.effects.sounds-enabled, and nothing is scheduled while the plugin is disabled.
 */
final class Fx {
    // Void palette
    static final Color VOID_LIGHT = Color.fromRGB(200, 100, 255);
    static final Color VOID_MID = Color.fromRGB(125, 25, 215);
    static final Color VOID_DARK = Color.fromRGB(18, 0, 38);
    // Air palette
    static final Color AIR_WHITE = Color.fromRGB(248, 252, 255);
    static final Color AIR_SKY = Color.fromRGB(150, 215, 255);
    static final Color AIR_TEAL = Color.fromRGB(110, 235, 225);
    // Voltage palette
    static final Color VOLT_BLUE = Color.fromRGB(70, 170, 255);
    static final Color VOLT_WHITE = Color.fromRGB(235, 248, 255);
    static final Color VOLT_YELLOW = Color.fromRGB(255, 232, 90);
    // Pyro palette
    static final Color PYRO_GOLD = Color.fromRGB(255, 205, 65);
    static final Color PYRO_ORANGE = Color.fromRGB(255, 105, 15);
    static final Color PYRO_RED = Color.fromRGB(150, 25, 8);
    // Misc
    static final Color GOLD = Color.fromRGB(255, 215, 90);
    static final Color STORM_GREY = Color.fromRGB(70, 72, 92);
    static final Color ASH_GREY = Color.fromRGB(90, 90, 100);

    private final JavaPlugin plugin;

    Fx(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Core helpers
    // ------------------------------------------------------------------

    private boolean particlesOn() {
        return plugin.getConfig().getBoolean("settings.effects.particles-enabled", true);
    }

    private boolean soundsOn() {
        return plugin.getConfig().getBoolean("settings.effects.sounds-enabled", true);
    }

    private static boolean ok(Location l) {
        return l != null && l.getWorld() != null;
    }

    private static double rnd() {
        return ThreadLocalRandom.current().nextDouble();
    }

    private static double rnd(double spread) {
        return (ThreadLocalRandom.current().nextDouble() - 0.5) * 2.0 * spread;
    }

    /** Starts a repeating task, but only while the plugin is enabled (safe to call from onDisable paths). */
    private void start(BukkitRunnable task, long period) {
        if (!plugin.isEnabled()) return;
        task.runTaskTimer(plugin, 0L, period);
    }

    void dust(Location l, int count, double ox, double oy, double oz, Color color, float size) {
        if (!particlesOn() || !ok(l)) return;
        l.getWorld().spawnParticle(Particle.DUST, l, count, ox, oy, oz, 0, new Particle.DustOptions(color, size));
    }

    void blend(Location l, int count, double ox, double oy, double oz, Color from, Color to, float size) {
        if (!particlesOn() || !ok(l)) return;
        l.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, l, count, ox, oy, oz, 0,
                new Particle.DustTransition(from, to, size));
    }

    void puff(Particle particle, Location l, int count, double ox, double oy, double oz, double speed) {
        if (!particlesOn() || !ok(l)) return;
        l.getWorld().spawnParticle(particle, l, count, ox, oy, oz, speed);
    }

    /** One particle that travels in the given direction (count 0 means the offset is a velocity). */
    private void push(Particle particle, Location l, double dx, double dy, double dz, double speed) {
        if (!particlesOn() || !ok(l)) return;
        l.getWorld().spawnParticle(particle, l, 0, dx, dy, dz, speed);
    }

    void sound(Location l, Sound s, float volume, float pitch) {
        if (!soundsOn() || !ok(l)) return;
        l.getWorld().playSound(l, s, volume, pitch);
    }

    /** Plays a sound only the given player can hear. */
    void privateSound(Player player, Sound s, float volume, float pitch) {
        if (!soundsOn() || player == null || !player.isOnline()) return;
        player.playSound(player.getLocation(), s, volume, pitch);
    }

    void privateSoundLater(final Player player, long delayTicks, final Sound s, final float volume, final float pitch) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> privateSound(player, s, volume, pitch), Math.max(1L, delayTicks));
    }

    // ------------------------------------------------------------------
    // Shapes
    // ------------------------------------------------------------------

    void ring(Location c, double radius, int points, double yOffset, double rotation, Color from, Color to, float size) {
        if (!particlesOn() || !ok(c)) return;
        for (int i = 0; i < points; i++) {
            double a = rotation + (Math.PI * 2.0 * i / points);
            Location at = c.clone().add(Math.cos(a) * radius, yOffset, Math.sin(a) * radius);
            blend(at, 1, 0, 0, 0, from, to, size);
        }
    }

    /** A flat ring of particles that fly outward from the center. */
    void outwardRing(Particle particle, Location c, int points, double speed) {
        if (!particlesOn() || !ok(c)) return;
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            push(particle, c, Math.cos(a), 0.02, Math.sin(a), speed);
        }
    }

    void sphere(Location c, double radius, int points, Color from, Color to, float size) {
        if (!particlesOn() || !ok(c)) return;
        for (int i = 0; i < points; i++) {
            double u = rnd() * 2.0 - 1.0;
            double a = rnd() * Math.PI * 2.0;
            double r = Math.sqrt(Math.max(0.0, 1.0 - u * u));
            Location at = c.clone().add(Math.cos(a) * r * radius, u * radius, Math.sin(a) * r * radius);
            blend(at, 1, 0, 0, 0, from, to, size);
        }
    }

    /** An expanding ground shockwave ring. */
    void shockwave(Location center, final double maxRadius, final int ticks, final Color from, final Color to, final Particle outward) {
        if (!particlesOn() || !ok(center) || !plugin.isEnabled()) return;
        final Location c = center.clone();
        final int total = Math.max(1, ticks);
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = maxRadius * t / total;
                int points = Math.max(12, (int) (r * 9.0));
                ring(c, r, points, 0.12, t * 0.25, from, to, 1.35f);
                if (outward != null && t % 2 == 0) outwardRing(outward, c.clone().add(0, 0.15, 0), Math.max(8, points / 2), 0.12);
                if (t >= total) cancel();
            }
        }, 1L);
    }

    /** A rising two-strand spiral that follows the player. */
    void helix(final Player player, final int ticks, final double radius, final double height,
               final Color from, final Color to, final Particle accent) {
        if (!particlesOn() || player == null || !plugin.isEnabled()) return;
        final int total = Math.max(1, ticks);
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }
                t++;
                double progress = (double) t / total;
                Location base = player.getLocation();
                for (int strand = 0; strand < 2; strand++) {
                    double a = t * 0.55 + strand * Math.PI;
                    Location at = base.clone().add(Math.cos(a) * radius, progress * height, Math.sin(a) * radius);
                    blend(at, 2, 0.03, 0.03, 0.03, from, to, 1.25f);
                    if (accent != null) puff(accent, at, 1, 0.02, 0.02, 0.02, 0.0);
                }
                if (t >= total) cancel();
            }
        }, 1L);
    }

    /** A jagged vertical bolt that ends at the given ground location. */
    void skyBolt(Location ground) {
        if (!particlesOn() || !ok(ground)) return;
        double height = 20.0;
        double step = 0.7;
        double jitter = 0.0;
        double ox = 0.0;
        double oz = 0.0;
        for (double y = height; y >= 0.0; y -= step) {
            double taper = y / height;
            jitter = 0.45 * taper;
            ox += rnd(jitter);
            oz += rnd(jitter);
            ox *= 0.92;
            oz *= 0.92;
            Location at = ground.clone().add(ox * taper, y, oz * taper);
            dust(at, 1, 0, 0, 0, VOLT_BLUE, 1.3f);
            dust(at, 1, 0.05, 0.05, 0.05, VOLT_WHITE, 0.8f);
            if (rnd() < 0.3) puff(Particle.ELECTRIC_SPARK, at, 1, 0.1, 0.1, 0.1, 0.02);
        }
    }

    // ------------------------------------------------------------------
    // Theme helpers
    // ------------------------------------------------------------------

    private static Color themePrimary(String anomaly) {
        return switch (anomaly) {
            case "VOID" -> VOID_LIGHT;
            case "AIR" -> AIR_WHITE;
            case "PYRO" -> PYRO_ORANGE;
            case "FROST" -> FROST;
            case "EARTH" -> EARTH;
            case "NATURE" -> NATURE;
            case "LIGHT" -> LIGHT;
            case "LUCK" -> Color.fromRGB(70, 230, 125);
            default -> VOLT_BLUE;
        };
    }

    private static Color themeSecondary(String anomaly) {
        return switch (anomaly) {
            case "VOID" -> VOID_DARK;
            case "AIR" -> AIR_SKY;
            case "PYRO" -> PYRO_GOLD;
            case "FROST" -> Color.fromRGB(225, 250, 255);
            case "EARTH" -> Color.fromRGB(225, 175, 105);
            case "NATURE" -> Color.fromRGB(185, 255, 135);
            case "LIGHT" -> Color.fromRGB(255, 255, 245);
            case "LUCK" -> Color.fromRGB(255, 215, 70);
            default -> VOLT_YELLOW;
        };
    }

    private static Particle themeParticle(String anomaly) {
        return switch (anomaly) {
            case "VOID" -> Particle.REVERSE_PORTAL;
            case "AIR" -> Particle.CLOUD;
            case "PYRO" -> Particle.FLAME;
            case "FROST" -> Particle.SNOWFLAKE;
            case "EARTH" -> Particle.CLOUD;
            case "NATURE" -> Particle.HAPPY_VILLAGER;
            case "LIGHT" -> Particle.END_ROD;
            case "LUCK" -> Particle.TOTEM_OF_UNDYING;
            default -> Particle.ELECTRIC_SPARK;
        };
    }

    // ------------------------------------------------------------------
    // Progression / roller (sounds here are private to the player)
    // ------------------------------------------------------------------

    void stageUp(Player p, int stage) {
        Location body = p.getLocation().add(0, 1, 0);
        Color from = stage >= 3 ? GOLD : AIR_TEAL;
        Color to = stage >= 3 ? VOID_LIGHT : VOLT_WHITE;
        helix(p, 24, 1.0, 2.4, from, to, Particle.END_ROD);
        shockwave(p.getLocation(), stage >= 3 ? 5.5 : 4.0, 8, from, to, Particle.END_ROD);
        puff(Particle.END_ROD, body, stage >= 3 ? 70 : 45, 0.6, 0.9, 0.6, 0.08);
        sphere(body, 1.6, stage >= 3 ? 70 : 40, from, to, 1.3f);

        privateSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.0f);
        privateSound(p, Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.4f);
        privateSoundLater(p, 4, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.0f);
        privateSoundLater(p, 7, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.3f);
        privateSoundLater(p, 10, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.7f);
        privateSoundLater(p, 14, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.0f);
        if (stage >= 3) {
            privateSoundLater(p, 6, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.3f, 1.4f);
            privateSoundLater(p, 18, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1.0f);
            privateSoundLater(p, 22, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1.3f);
        } else {
            privateSoundLater(p, 18, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.9f, 1.2f);
        }
    }

    void stageDown(Player p) {
        Location body = p.getLocation().add(0, 1, 0);
        puff(Particle.SMOKE, body, 40, 0.5, 0.7, 0.5, 0.03);
        sphere(body, 1.2, 30, ASH_GREY, VOID_DARK, 1.4f);
        shockwave(p.getLocation(), 3.0, 6, ASH_GREY, VOID_DARK, Particle.SMOKE);
        privateSound(p, Sound.ENTITY_WITHER_HURT, 0.7f, 0.7f);
        privateSoundLater(p, 5, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 0.7f);
    }

    void assigned(Player p, String anomaly) {
        Color a = themePrimary(anomaly);
        Color b = themeSecondary(anomaly);
        Location body = p.getLocation().add(0, 1, 0);
        helix(p, 20, 1.1, 2.2, a, b, themeParticle(anomaly));
        shockwave(p.getLocation(), 4.5, 8, a, b, themeParticle(anomaly));
        sphere(body, 1.5, 55, a, b, 1.3f);

        if ("VOID".equals(anomaly)) {
            privateSound(p, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 0.6f);
            privateSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 0.7f);
            privateSoundLater(p, 8, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.3f, 1.6f);
        } else if ("AIR".equals(anomaly)) {
            privateSound(p, Sound.ENTITY_PHANTOM_FLAP, 1f, 0.8f);
            privateSound(p, Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.6f);
            privateSoundLater(p, 8, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.2f);
        } else {
            privateSound(p, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.7f, 1.4f);
            privateSound(p, Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.8f);
            privateSoundLater(p, 8, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.35f, 1.5f);
        }
        privateSoundLater(p, 12, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.0f);
        privateSoundLater(p, 16, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
    }

    void rollTick(Player p, String shown, int frame) {
        Color a = themePrimary(shown);
        Color b = themeSecondary(shown);
        Location body = p.getLocation().add(0, 1, 0);
        ring(p.getLocation(), 0.9 + frame * 0.07, 22, 0.15 + frame * 0.2, frame * 0.6, a, b, 1.2f);
        puff(themeParticle(shown), body, 14, 0.45, 0.65, 0.45, 0.05);
        privateSound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, 1.0f + frame * 0.12f);
        privateSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 1.0f + frame * 0.1f);
    }

    void rerollStart(Player p) {
        Location body = p.getLocation().add(0, 1, 0);
        puff(Particle.PORTAL, body, 90, 0.8, 1.0, 0.8, 0.12);
        shockwave(p.getLocation(), 4.0, 7, VOID_LIGHT, VOID_DARK, Particle.REVERSE_PORTAL);
        privateSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 0.7f);
        privateSoundLater(p, 10, Sound.BLOCK_BEACON_AMBIENT, 0.8f, 0.6f);
        privateSoundLater(p, 22, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 1.0f);
    }

    void rerollOrbitPoint(Location at, String anomaly, int index) {
        if (!ok(at)) return;
        Color color = switch (anomaly) {
            case "VOID" -> VOID_LIGHT;
            case "VOLTAGE" -> VOLT_BLUE;
            case "AIR" -> AIR_WHITE;
            case "PYRO" -> PYRO_ORANGE;
            case "FROST" -> Color.fromRGB(100, 220, 255);
            case "EARTH" -> Color.fromRGB(145, 105, 65);
            case "NATURE" -> Color.fromRGB(65, 205, 95);
            case "LIGHT" -> Color.fromRGB(255, 240, 150);
            default -> Color.WHITE;
        };
        // Keep each orbit strand a single, consistent color.
        dust(at, 2, 0.025, 0.025, 0.025, color, 1.35f);
    }

    void rerollPoint(Location at, int index) {
        puff(Particle.PORTAL, at, 2, 0.04, 0.05, 0.04, 0.01);
        blend(at, 1, 0.02, 0.03, 0.02, VOID_LIGHT, VOID_DARK, 1.2f);
        if (index % 3 == 0) puff(Particle.DRAGON_BREATH, at, 1, 0.02, 0.03, 0.02, 0.005);
    }

    void rerollFinish(Player p) {
        Location body = p.getLocation().add(0, 1, 0);
        puff(Particle.WITCH, body, 55, 0.7, 0.8, 0.7, 0.08);
        sphere(body, 1.8, 60, VOID_LIGHT, VOID_DARK, 1.3f);
        shockwave(p.getLocation(), 5.0, 8, VOID_LIGHT, VOID_DARK, Particle.REVERSE_PORTAL);
    }

    void craftSuccess(Player p) {
        Location body = p.getLocation().add(0, 1, 0);
        puff(Particle.END_ROD, body, 25, 0.5, 0.7, 0.5, 0.05);
        sphere(body, 1.2, 35, GOLD, VOLT_WHITE, 1.2f);
        privateSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
        privateSoundLater(p, 3, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.5f);
        privateSoundLater(p, 6, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
    }

    void purchase(Player p) {
        Location body = p.getLocation().add(0, 1, 0);
        puff(Particle.WITCH, body, 20, 0.4, 0.5, 0.4, 0.05);
        dust(body, 25, 0.5, 0.6, 0.5, GOLD, 1.1f);
        privateSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        privateSoundLater(p, 3, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.6f);
    }

    void traderAmbient(Location center) {
        puff(Particle.PORTAL, center, 4, 0.45, 0.6, 0.45, 0.02);
        blend(center, 2, 0.4, 0.55, 0.4, VOID_LIGHT, VOID_DARK, 1.0f);
        if (rnd() < 0.35) puff(Particle.END_ROD, center.clone().add(0, 0.6, 0), 1, 0.3, 0.3, 0.3, 0.01);
    }

    // ------------------------------------------------------------------
    // Void
    // ------------------------------------------------------------------

    void voidCollapse(final Location center) {
        if (!ok(center)) return;
        Location ground = center.clone().add(0, -0.85, 0);
        // Black hole core
        dust(center, 90, 0.8, 0.85, 0.8, VOID_MID, 1.5f);
        dust(center, 90, 0.8, 0.85, 0.8, VOID_DARK, 1.4f);
        puff(Particle.SMOKE, center, 40, 0.5, 0.6, 0.5, 0.05);
        puff(Particle.REVERSE_PORTAL, center, 70, 0.7, 0.8, 0.7, 0.2);
        sphere(center, 1.8, 70, VOID_LIGHT, VOID_DARK, 1.4f);
        shockwave(ground, 5.0, 8, VOID_LIGHT, VOID_DARK, Particle.SMOKE);
        sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.35f, 1.4f);
        sound(center, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 0.6f);
        // Rising void vortex
        if (!particlesOn() || !plugin.isEnabled()) return;
        final Location c = center.clone();
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = Math.max(0.2, 1.8 - t * 0.14);
                for (int strand = 0; strand < 3; strand++) {
                    double a = t * 0.7 + strand * (Math.PI * 2.0 / 3.0);
                    Location at = c.clone().add(Math.cos(a) * r, -0.8 + t * 0.2, Math.sin(a) * r);
                    blend(at, 2, 0.03, 0.03, 0.03, VOID_LIGHT, VOID_DARK, 1.3f);
                    puff(Particle.REVERSE_PORTAL, at, 1, 0.02, 0.02, 0.02, 0.0);
                }
                if (t >= 12) cancel();
            }
        }, 1L);
    }

    void voidStepOut(final Location old) {
        if (!ok(old)) return;
        final Location c = old.clone().add(0, 0.9, 0);
        puff(Particle.REVERSE_PORTAL, c, 60, 0.5, 1.0, 0.5, 0.1);
        dust(c, 40, 0.5, 0.9, 0.5, VOID_DARK, 1.5f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = Math.max(0.2, 1.5 - t * 0.28);
                ring(old, r, 16, 0.1 + t * 0.3, t * 0.8, VOID_LIGHT, VOID_DARK, 1.2f);
                if (t >= 5) cancel();
            }
        }, 1L);
    }

    void voidStepIn(Location dest) {
        if (!ok(dest)) return;
        Location c = dest.clone().add(0, 0.9, 0);
        puff(Particle.PORTAL, c, 70, 0.5, 1.0, 0.5, 0.1);
        sphere(c, 1.4, 45, VOID_LIGHT, VOID_DARK, 1.3f);
        shockwave(dest, 3.5, 6, VOID_LIGHT, VOID_DARK, Particle.REVERSE_PORTAL);
    }

    void voidStepTrail(Location from, Location to) {
        if (!particlesOn() || !ok(from) || !ok(to) || !from.getWorld().equals(to.getWorld())) return;
        Vector span = to.toVector().subtract(from.toVector());
        double length = span.length();
        if (length < 0.5 || length > 64.0) return;
        Vector dir = span.clone().multiply(1.0 / length);
        for (double d = 0.0; d <= length; d += 0.45) {
            Location at = from.clone().add(dir.clone().multiply(d)).add(0, 0.95, 0);
            blend(at, 1, 0.12, 0.2, 0.12, VOID_LIGHT, VOID_DARK, 1.2f);
            if (rnd() < 0.35) puff(Particle.REVERSE_PORTAL, at, 1, 0.1, 0.15, 0.1, 0.02);
        }
    }

    void domainStart(Location origin, int radius) {
        if (!ok(origin)) return;
        shockwave(origin, radius + 1.0, 12, VOID_LIGHT, VOID_DARK, Particle.REVERSE_PORTAL);
        puff(Particle.PORTAL, origin.clone().add(0, 2, 0), 180, 3.5, 2.5, 3.5, 0.12);
        sphere(origin.clone().add(0, 2, 0), 3.5, 60, VOID_LIGHT, VOID_DARK, 1.5f);
        sound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6f, 0.6f);
        sound(origin, Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.5f, 0.6f);
    }

    void domainLayer(World world, int minX, int maxX, int minZ, int maxZ, int y) {
        if (!particlesOn() || world == null) return;
        for (int x = minX; x <= maxX; x += 2) {
            domainWallPoint(world, x + 0.5, y + 0.5, minZ + 0.5);
            domainWallPoint(world, x + 0.5, y + 0.5, maxZ + 0.5);
        }
        for (int z = minZ; z <= maxZ; z += 2) {
            domainWallPoint(world, minX + 0.5, y + 0.5, z + 0.5);
            domainWallPoint(world, maxX + 0.5, y + 0.5, z + 0.5);
        }
    }

    private void domainWallPoint(World world, double x, double y, double z) {
        Location at = new Location(world, x, y, z);
        blend(at, 1, 0.25, 0.25, 0.25, VOID_LIGHT, VOID_DARK, 1.4f);
        if (rnd() < 0.25) puff(Particle.REVERSE_PORTAL, at, 1, 0.2, 0.2, 0.2, 0.02);
    }

    void domainSeal(Location center) {
        if (!ok(center)) return;
        sphere(center.clone().add(0, 3, 0), 4.5, 90, VOID_LIGHT, VOID_DARK, 1.6f);
        puff(Particle.SMOKE, center.clone().add(0, 3, 0), 80, 3.0, 3.0, 3.0, 0.03);
        shockwave(center, 8.0, 10, VOID_LIGHT, VOID_DARK, Particle.SMOKE);
        sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 0.5f);
        sound(center, Sound.BLOCK_END_PORTAL_SPAWN, 0.5f, 0.8f);
    }

    /** Instant effect only (used while the domain is being restored, possibly during shutdown). */
    void voidDissipate(Location at) {
        puff(Particle.REVERSE_PORTAL, at, 30, 0.4, 0.7, 0.4, 0.06);
        dust(at, 25, 0.45, 0.7, 0.45, VOID_MID, 1.3f);
        puff(Particle.SMOKE, at, 12, 0.4, 0.6, 0.4, 0.02);
    }

    void voidKillHeal(Location at) {
        puff(Particle.REVERSE_PORTAL, at, 30, 0.4, 0.6, 0.4, 0.05);
        sphere(at, 1.4, 30, VOID_LIGHT, VOID_DARK, 1.2f);
        puff(Particle.HEART, at.clone().add(0, 0.8, 0), 4, 0.4, 0.3, 0.4, 0.0);
    }

    void darkMatter(Location at) {
        puff(Particle.REVERSE_PORTAL, at, 22, 0.35, 0.5, 0.35, 0.05);
        dust(at.clone().add(0, 1, 0), 18, 0.35, 0.5, 0.35, VOID_MID, 1.3f);
        dust(at.clone().add(0, 1, 0), 12, 0.3, 0.45, 0.3, VOID_DARK, 1.2f);
    }

    // ------------------------------------------------------------------
    // Air
    // ------------------------------------------------------------------

    void airJump(Location at) {
        if (!ok(at)) return;
        puff(Particle.CLOUD, at, 22, 0.4, 0.2, 0.4, 0.05);
        outwardRing(Particle.CLOUD, at.clone().add(0, 0.1, 0), 16, 0.18);
        ring(at, 0.9, 16, 0.1, 0.0, AIR_WHITE, AIR_SKY, 1.2f);
        puff(Particle.SWEEP_ATTACK, at.clone().add(0, 0.2, 0), 1, 0, 0, 0, 0);
        sound(at, Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.5f);
    }

    void airDashStart(Location at) {
        if (!ok(at)) return;
        Location c = at.clone().add(0, 0.9, 0);
        puff(Particle.CLOUD, c, 25, 0.4, 0.5, 0.4, 0.08);
        ring(at, 1.1, 18, 0.9, 0.0, AIR_WHITE, AIR_SKY, 1.2f);
        puff(Particle.SWEEP_ATTACK, c, 2, 0.3, 0.3, 0.3, 0);
        sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.6f);
    }

    void airDashTrail(Location current, int tick) {
        if (!ok(current)) return;
        Location c = current.clone().add(0, 0.9, 0);
        blend(c, 6, 0.3, 0.35, 0.3, AIR_WHITE, AIR_SKY, 1.3f);
        puff(Particle.CLOUD, c, 6, 0.25, 0.3, 0.25, 0.02);
        puff(Particle.WHITE_ASH, c, 5, 0.2, 0.25, 0.2, 0.01);
        for (int strand = 0; strand < 2; strand++) {
            double a = tick * 1.2 + strand * Math.PI;
            Location at = c.clone().add(Math.cos(a) * 0.7, Math.sin(a) * 0.5, Math.sin(a) * 0.7);
            blend(at, 1, 0, 0, 0, AIR_TEAL, AIR_WHITE, 1.1f);
        }
    }

    void galeBurst(Location center, double radius) {
        if (!ok(center)) return;
        Location ground = center.clone().add(0, -0.8, 0);
        puff(Particle.CLOUD, center, 45, radius / 2.4, 0.7, radius / 2.4, 0.07);
        puff(Particle.SWEEP_ATTACK, center, 8, radius / 2.5, 0.45, radius / 2.5, 0);
        shockwave(ground, radius, 7, AIR_WHITE, AIR_SKY, Particle.CLOUD);
        shockwave(center, radius * 0.7, 5, AIR_TEAL, AIR_WHITE, null);
        sphere(center, radius * 0.45, 40, AIR_WHITE, AIR_SKY, 1.3f);
        sound(center, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 1.3f);
    }

    void tempestLaunch(Location at) {
        if (!ok(at)) return;
        puff(Particle.CLOUD, at, 35, 0.5, 0.2, 0.5, 0.12);
        outwardRing(Particle.CLOUD, at.clone().add(0, 0.1, 0), 20, 0.22);
        shockwave(at, 3.5, 5, AIR_WHITE, AIR_SKY, null);
        sound(at, Sound.ENTITY_BAT_TAKEOFF, 0.8f, 0.7f);
    }

    void tempestTrail(Location at, int tick) {
        if (!ok(at)) return;
        puff(Particle.CLOUD, at, 10, 0.22, 0.25, 0.22, 0.02);
        puff(Particle.WHITE_ASH, at, 6, 0.16, 0.2, 0.16, 0.01);
        for (int strand = 0; strand < 3; strand++) {
            double a = tick * 0.9 + strand * (Math.PI * 2.0 / 3.0);
            Location p = at.clone().add(Math.cos(a) * 0.8, 0.6 + Math.sin(tick * 0.5 + strand) * 0.3, Math.sin(a) * 0.8);
            blend(p, 1, 0, 0, 0, AIR_WHITE, AIR_SKY, 1.3f);
        }
    }

    void tempestImpact(final Location center, final double radius) {
        if (!ok(center)) return;
        puff(Particle.CLOUD, center, 80, radius / 2.2, 0.6, radius / 2.2, 0.09);
        puff(Particle.SWEEP_ATTACK, center, 12, radius / 2.2, 0.4, radius / 2.2, 0);
        puff(Particle.EXPLOSION_EMITTER, center, 1, 0, 0, 0, 0);
        puff(Particle.SONIC_BOOM, center.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
        puff(Particle.WHITE_ASH, center, 60, radius / 2.5, 0.5, radius / 2.5, 0.12);
        outwardRing(Particle.CLOUD, center.clone().add(0, 0.2, 0), 36, 0.35);
        shockwave(center, radius, 8, AIR_WHITE, AIR_SKY, Particle.CLOUD);
        sphere(center.clone().add(0, 0.8, 0), radius * 0.4, 50, AIR_WHITE, AIR_TEAL, 1.5f);
        sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.45f, 1.5f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        // Second, slower shockwave plus a rising column of wind.
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (t == 3) shockwave(center, radius * 0.8, 6, AIR_TEAL, AIR_WHITE, null);
                for (int strand = 0; strand < 2; strand++) {
                    double a = t * 0.8 + strand * Math.PI;
                    Location at = center.clone().add(Math.cos(a) * 1.0, t * 0.35, Math.sin(a) * 1.0);
                    blend(at, 2, 0.05, 0.05, 0.05, AIR_WHITE, AIR_SKY, 1.4f);
                }
                if (t >= 10) cancel();
            }
        }, 1L);
    }

    void airLandingBurst(Location center, double radius) {
        if (!ok(center)) return;
        puff(Particle.CLOUD, center, 40, radius / 2.2, 0.3, radius / 2.2, 0.06);
        puff(Particle.SWEEP_ATTACK, center, 5, radius / 2.5, 0.2, radius / 2.5, 0);
        outwardRing(Particle.CLOUD, center.clone().add(0, 0.15, 0), 24, 0.25);
        shockwave(center, radius, 5, AIR_WHITE, AIR_SKY, null);
    }

    void airDeflect(Location at) {
        sphere(at.clone().add(0, 1, 0), 0.9, 14, AIR_WHITE, AIR_SKY, 1.0f);
        puff(Particle.CLOUD, at.clone().add(0, 1, 0), 5, 0.25, 0.3, 0.25, 0.01);
    }

    // ------------------------------------------------------------------
    // Voltage
    // ------------------------------------------------------------------

    void voltageAura(Location body, int stacks) {
        if (!ok(body)) return;
        puff(Particle.ELECTRIC_SPARK, body, 2 + stacks, 0.2, 0.35, 0.2, 0.01);
        int points = 3 + stacks;
        double offset = rnd() * Math.PI * 2.0;
        for (int i = 0; i < points; i++) {
            double a = offset + Math.PI * 2.0 * i / points;
            Location at = body.clone().add(Math.cos(a) * 0.65, rnd(0.6), Math.sin(a) * 0.65);
            blend(at, 1, 0, 0, 0, VOLT_BLUE, VOLT_WHITE, 1.0f);
        }
    }

    void comboHit(Location body) {
        puff(Particle.ELECTRIC_SPARK, body, 10, 0.25, 0.35, 0.25, 0.04);
        dust(body, 8, 0.25, 0.35, 0.25, VOLT_YELLOW, 0.9f);
    }

    void fizzle(Location body) {
        puff(Particle.ELECTRIC_SPARK, body, 14, 0.35, 0.45, 0.35, 0.05);
        puff(Particle.SMOKE, body, 6, 0.25, 0.35, 0.25, 0.01);
    }

    void arcShield(Location body) {
        if (!ok(body)) return;
        sphere(body, 1.15, 55, VOLT_BLUE, VOLT_WHITE, 1.1f);
        puff(Particle.ELECTRIC_SPARK, body, 28, 0.55, 0.6, 0.55, 0.08);
        ring(body, 1.1, 24, 0.0, 0.0, VOLT_YELLOW, VOLT_WHITE, 1.1f);
        sound(body, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.8f);
    }

    void overload(Location at) {
        if (!ok(at)) return;
        Location body = at.clone().add(0, 1, 0);
        puff(Particle.ELECTRIC_SPARK, body, 35, 0.5, 0.6, 0.5, 0.1);
        dust(body, 25, 0.5, 0.6, 0.5, VOLT_YELLOW, 1.2f);
        dust(body, 20, 0.5, 0.6, 0.5, VOLT_WHITE, 1.0f);
        shockwave(at, 2.5, 4, VOLT_YELLOW, VOLT_WHITE, null);
        sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.4f, 1.6f);
    }

    void dashStart(Location at, boolean overcharged) {
        if (!ok(at)) return;
        Location c = at.clone().add(0, 0.9, 0);
        puff(Particle.ELECTRIC_SPARK, c, overcharged ? 60 : 40, 0.5, 0.7, 0.5, 0.15);
        ring(at, 1.2, 20, 0.9, 0.0, VOLT_BLUE, overcharged ? VOLT_YELLOW : VOLT_WHITE, 1.3f);
        shockwave(at, 3.0, 4, VOLT_BLUE, VOLT_WHITE, null);
        sound(at, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.3f, overcharged ? 1.5f : 1.9f);
    }

    void dashTrail(Location current, boolean overcharged) {
        if (!ok(current)) return;
        Location c = current.clone().add(0, 0.9, 0);
        Color accent = overcharged ? VOLT_YELLOW : VOLT_WHITE;
        for (int i = 0; i < 7; i++) {
            Location at = c.clone().add(rnd(0.5), rnd(0.6), rnd(0.5));
            blend(at, 1, 0, 0, 0, VOLT_BLUE, accent, 1.2f);
        }
        puff(Particle.ELECTRIC_SPARK, c, overcharged ? 26 : 18, 0.45, 0.55, 0.45, 0.1);
        if (rnd() < 0.5) {
            // A short crackling arc branching off the dash.
            Location a = c.clone().add(rnd(0.3), rnd(0.4), rnd(0.3));
            Vector branch = new Vector(rnd(1.0), rnd(1.0), rnd(1.0));
            if (branch.lengthSquared() > 0.0001) {
                branch.normalize();
                for (double d = 0.0; d < 1.4; d += 0.25) {
                    Location at = a.clone().add(branch.clone().multiply(d)).add(rnd(0.08), rnd(0.08), rnd(0.08));
                    dust(at, 1, 0, 0, 0, VOLT_WHITE, 0.8f);
                }
            }
        }
    }

    /** Lighter version for rapid barrages such as Godstrike. */
    void strikeImpactLite(Location ground) {
        if (!ok(ground)) return;
        skyBolt(ground);
        Location lift = ground.clone().add(0, 0.2, 0);
        puff(Particle.ELECTRIC_SPARK, lift, 40, 0.7, 0.5, 0.7, 0.12);
        dust(lift, 12, 0.6, 0.4, 0.6, VOLT_BLUE, 1.3f);
        outwardRing(Particle.ELECTRIC_SPARK, lift, 12, 0.25);
        sound(ground, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.4f);
    }

    void strikeImpact(Location ground, double radius) {
        if (!ok(ground)) return;
        skyBolt(ground);
        Location lift = ground.clone().add(0, 0.2, 0);
        puff(Particle.ELECTRIC_SPARK, lift, 70, 0.8, 0.6, 0.8, 0.15);
        dust(lift, 25, 0.8, 0.5, 0.8, VOLT_BLUE, 1.4f);
        dust(lift, 18, 0.6, 0.4, 0.6, VOLT_WHITE, 1.1f);
        puff(Particle.END_ROD, lift, 10, 0.4, 0.4, 0.4, 0.15);
        outwardRing(Particle.ELECTRIC_SPARK, lift, 24, 0.3);
        shockwave(ground, Math.max(2.0, radius), 6, VOLT_BLUE, VOLT_WHITE, null);
        sound(ground, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.7f, 1.3f);
    }

    void thunderstormCloud(Location center, double radius) {
        if (!particlesOn() || !ok(center)) return;
        Location cloud = center.clone().add(0, 9.0, 0);
        for (int i = 0; i < 70; i++) {
            double a = rnd() * Math.PI * 2.0;
            double r = Math.sqrt(rnd()) * radius;
            Location at = cloud.clone().add(Math.cos(a) * r, rnd(0.8), Math.sin(a) * r);
            dust(at, 1, 0.1, 0.1, 0.1, STORM_GREY, 2.6f);
            if (rnd() < 0.15) puff(Particle.ELECTRIC_SPARK, at, 2, 0.3, 0.3, 0.3, 0.05);
        }
        shockwave(center, radius, 8, VOLT_BLUE, VOLT_WHITE, null);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 0.7f);
    }

    void godstrikeCharge(final Location center, final double radius) {
        if (!ok(center)) return;
        puff(Particle.ELECTRIC_SPARK, center.clone().add(0, 1, 0), 120, 1.5, 1.5, 1.5, 0.2);
        sphere(center.clone().add(0, 1.2, 0), 2.2, 80, VOLT_YELLOW, VOLT_WHITE, 1.5f);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.6f);
        sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (t % 8 == 1) shockwave(center, radius, 8, VOLT_BLUE, VOLT_WHITE, Particle.ELECTRIC_SPARK);
                for (int strand = 0; strand < 3; strand++) {
                    double a = t * 0.6 + strand * (Math.PI * 2.0 / 3.0);
                    Location at = center.clone().add(Math.cos(a) * 1.4, t * 0.25, Math.sin(a) * 1.4);
                    blend(at, 2, 0.05, 0.05, 0.05, VOLT_YELLOW, VOLT_WHITE, 1.4f);
                }
                if (t >= 16) cancel();
            }
        }, 1L);
    }

    // ------------------------------------------------------------------
    // Pyro
    // ------------------------------------------------------------------

    void pyroFlameBurst(Location from, Location to) {
        if (!ok(from) || !ok(to) || !from.getWorld().equals(to.getWorld())) return;
        Vector span = to.toVector().subtract(from.toVector());
        double length = Math.min(40.0, span.length());
        if (length < 0.1) return;
        Vector direction = span.clone().normalize();
        for (double d = 0.0; d <= length; d += 0.35) {
            Location point = from.clone().add(direction.clone().multiply(d));
            puff(Particle.FLAME, point, 5, 0.10, 0.10, 0.10, 0.015);
            if (((int) (d * 10)) % 3 == 0) {
                blend(point, 2, 0.08, 0.08, 0.08, PYRO_GOLD, PYRO_RED, 1.25f);
                puff(Particle.SMOKE, point, 1, 0.06, 0.06, 0.06, 0.01);
            }
        }
        puff(Particle.FLAME, to, 35, 0.45, 0.55, 0.45, 0.08);
        puff(Particle.LAVA, to, 12, 0.35, 0.35, 0.35, 0.02);
        sphere(to, 0.9, 32, PYRO_GOLD, PYRO_RED, 1.25f);
        sound(to, Sound.ITEM_FIRECHARGE_USE, 0.8f, 0.8f);
    }

    void pyroMagmaEruption(final Location center, final double radius) {
        if (!ok(center)) return;
        Location ground = center.clone().add(0, 0.15, 0);
        ring(ground, radius, 48, 0.0, 0.0, PYRO_GOLD, PYRO_RED, 1.5f);
        puff(Particle.LAVA, ground, 35, radius * 0.45, 0.15, radius * 0.45, 0.02);
        puff(Particle.SMOKE, ground, 30, radius * 0.4, 0.2, radius * 0.4, 0.025);
        sound(center, Sound.BLOCK_LAVA_POP, 1.0f, 0.65f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        final Location origin = center.clone();
        start(new BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                tick++;
                for (int column = 0; column < 7; column++) {
                    double angle = (Math.PI * 2.0 * column / 7.0) + tick * 0.12;
                    double distance = column == 0 ? 0.0 : radius * (0.35 + 0.08 * (column % 3));
                    Location base = origin.clone().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                    double height = Math.max(0.2, (4.2 - tick * 0.35) * (column == 0 ? 1.0 : 0.72));
                    Location top = base.clone().add(0, height, 0);
                    puff(Particle.FLAME, top, 8, 0.22, 0.28, 0.22, 0.04);
                    puff(Particle.LAVA, top, 3, 0.16, 0.2, 0.16, 0.015);
                    blend(top, 4, 0.22, 0.25, 0.22, PYRO_GOLD, PYRO_RED, 1.4f);
                    puff(Particle.SMOKE, base.clone().add(0, height * 0.55, 0), 3, 0.18, 0.2, 0.18, 0.015);
                }
                if (tick == 3) shockwave(origin, radius, 7, PYRO_GOLD, PYRO_RED, Particle.FLAME);
                if (tick >= 9) cancel();
            }
        }, 1L);
    }

    void pyroMeteorCrash(final Location center, final double radius) {
        if (!ok(center)) return;
        Location core = center.clone().add(0, 0.3, 0);
        puff(Particle.EXPLOSION_EMITTER, core, 1, 0, 0, 0, 0);
        puff(Particle.FLAME, core, 110, radius * 0.45, 0.7, radius * 0.45, 0.09);
        puff(Particle.LAVA, core, 45, radius * 0.38, 0.45, radius * 0.38, 0.04);
        puff(Particle.SMOKE, core, 75, radius * 0.42, 0.65, radius * 0.42, 0.035);
        ring(center, radius, 64, 0.0, 0.0, PYRO_GOLD, PYRO_RED, 1.8f);
        shockwave(center, radius * 1.35, 8, PYRO_GOLD, PYRO_RED, Particle.FLAME);
        sound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.65f);
        sound(center, Sound.BLOCK_LAVA_POP, 0.9f, 0.55f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        final Location origin = center.clone();
        start(new BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                tick++;
                double currentRadius = radius * (1.0 + tick * 0.08);
                for (int i = 0; i < 4; i++) {
                    double angle = tick * 0.55 + i * Math.PI / 2.0;
                    Location ember = origin.clone().add(Math.cos(angle) * currentRadius, 0.5 + tick * 0.28,
                            Math.sin(angle) * currentRadius);
                    blend(ember, 3, 0.12, 0.18, 0.12, PYRO_GOLD, PYRO_RED, 1.35f);
                    puff(Particle.FLAME, ember, 2, 0.12, 0.16, 0.12, 0.025);
                }
                if (tick % 3 == 0) puff(Particle.SMOKE, origin.clone().add(0, tick * 0.18, 0),
                        8, radius * 0.3, 0.15, radius * 0.3, 0.01);
                if (tick >= 10) cancel();
            }
        }, 1L);
    }

    void pyroIgnite(Location body) {
        if (!ok(body)) return;
        sphere(body, 0.8, 24, PYRO_GOLD, PYRO_RED, 1.15f);
        puff(Particle.FLAME, body, 18, 0.28, 0.45, 0.28, 0.035);
        puff(Particle.SMOKE, body, 5, 0.18, 0.3, 0.18, 0.01);
        sound(body, Sound.ITEM_FIRECHARGE_USE, 0.45f, 1.35f);
    }

    private static final Color FROST=Color.fromRGB(100,220,255), FROST_WHITE=Color.fromRGB(235,250,255),
            EARTH=Color.fromRGB(145,105,65), EARTH_GOLD=Color.fromRGB(205,165,95),
            NATURE=Color.fromRGB(65,205,95), LIGHT=Color.fromRGB(255,240,150);

    void rimebrand(Location l,int n) {
        if (!ok(l)) return;
        Location body=l.clone().add(0,1,0);
        dust(body,18+n*4,.35,.55,.35,FROST,1.35f);
        blend(body,10+n*2,.25,.5,.25,FROST,FROST_WHITE,1.5f);
        ring(body,.7+n*.12,32,0,0,FROST,FROST_WHITE,1.25f);
        puff(Particle.SNOWFLAKE,body,18+n*3,.35,.55,.35,.04);
        // Three tiny orbiting ice shards make the mark readable while stacks build.
        for(int i=0;i<3;i++){
            double a=System.currentTimeMillis()*.004+i*Math.PI*2/3;
            Location shard=body.clone().add(Math.cos(a)*(.85+n*.05),Math.sin(a*1.4)*.25,Math.sin(a)*(.85+n*.05));
            blend(shard,3,0,0,0,FROST,FROST_WHITE,1.8f);
        }
        sound(l,Sound.BLOCK_AMETHYST_BLOCK_CHIME,.35f,1.25f+n*.08f);
    }

    void rimebrandShatter(Location l) {
        if(!ok(l))return;
        Location core=l.clone().add(0,1,0);
        puff(Particle.SNOWFLAKE,core,95,1,.9,1,.13);
        puff(Particle.END_ROD,core,28,.55,.7,.55,.1);
        ring(core,2.2,52,0,0,FROST,FROST_WHITE,1.8f);
        shockwave(l,3.2,7,FROST,FROST_WHITE,Particle.SNOWFLAKE);
        sound(l,Sound.BLOCK_GLASS_BREAK,1,.65f);
        sound(l,Sound.BLOCK_AMETHYST_CLUSTER_BREAK,.8f,1.1f);
    }

    void crystalShot(Location a,Location b) {
        if(!ok(a)||!ok(b))return;
        Vector v=b.toVector().subtract(a.toVector());double len=Math.min(30,v.length());if(len<.1)return;v.normalize();
        for(double d=0;d<len;d+=.22){
            Location point=a.clone().add(v.clone().multiply(d));
            blend(point,3,.035,.035,.035,FROST,FROST_WHITE,1.5f);
            if(((int)(d*10))%4==0)puff(Particle.SNOWFLAKE,point,2,.05,.05,.05,.01);
        }
        Location impact=b.clone().add(0,.8,0);
        puff(Particle.SNOWFLAKE,impact,30,.35,.45,.35,.07);
        ring(impact,.75,24,0,0,FROST,FROST_WHITE,1.3f);
        sound(b,Sound.BLOCK_AMETHYST_BLOCK_CHIME,.7f,1.6f);
    }

    void glacialWarning(Location c,double r) {
        if(!ok(c))return;
        ring(c,r,64,0,0,FROST,FROST_WHITE,1.6f);
        ring(c,r*.72,48,0,0,FROST,FROST,1.2f);
        puff(Particle.SNOWFLAKE,c.clone().add(0,1,0),95,r*.48,.8,r*.48,.05);
        sound(c,Sound.BLOCK_BEACON_AMBIENT,.65f,1.8f);
        if(!particlesOn()||!plugin.isEnabled())return;
        final Location origin=c.clone();
        start(new BukkitRunnable(){int tick=0;public void run(){
            tick++;
            double radius=r*(.35+tick*.065);
            ring(origin.clone().add(0,.12,0),radius,40,0,0,FROST,FROST_WHITE,1.25f);
            for(int i=0;i<5;i++){
                double angle=tick*.32+i*Math.PI*2/5;
                Location shard=origin.clone().add(Math.cos(angle)*r*.55,.3+tick*.16,Math.sin(angle)*r*.55);
                blend(shard,3,.04,.08,.04,FROST,FROST_WHITE,1.5f);
            }
            if(tick>=9)cancel();
        }},1L);
    }

    void glacialImpact(Location c) {
        if(!ok(c))return;
        Location core=c.clone().add(0,.35,0);
        puff(Particle.SNOWFLAKE,core,100,.85,1,.85,.12);
        puff(Particle.END_ROD,core,34,.5,.7,.5,.1);
        puff(Particle.CLOUD,core,22,.4,.25,.4,.025);
        ring(core,1.1,36,0,0,FROST,FROST_WHITE,1.6f);
        shockwave(c,2.8,7,FROST,FROST_WHITE,Particle.SNOWFLAKE);
        sound(c,Sound.BLOCK_GLASS_BREAK,1,.5f);
        sound(c,Sound.BLOCK_AMETHYST_BLOCK_RESONATE,.6f,1.4f);
    }

    void rimebrandFreeze(Location l) {
        if (!ok(l)) return;
        Location body = l.clone().add(0, 1.0, 0);
        sphere(body, 1.0, 72, FROST, FROST_WHITE, 1.8f);
        ring(body, 0.95, 40, 0, 0, FROST, FROST_WHITE, 1.7f);
        puff(Particle.SNOWFLAKE, body, 85, 0.65, 0.9, 0.65, 0.12);
        puff(Particle.END_ROD, body, 22, 0.35, 0.65, 0.35, 0.08);
        sound(l, Sound.BLOCK_GLASS_PLACE, 0.9f, 0.65f);
        sound(l, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 0.75f);
    }

    void rimebrandFreezeAura(Location l) {
        if (!ok(l)) return;
        Location body = l.clone().add(0, 1.0, 0);
        ring(body, 0.82, 24, 0, 0, FROST, FROST_WHITE, 1.15f);
        puff(Particle.SNOWFLAKE, body, 8, 0.32, 0.5, 0.32, 0.025);
        for (int i = 0; i < 4; i++) {
            double angle = System.currentTimeMillis() * 0.006 + i * Math.PI / 2.0;
            Location shard = body.clone().add(Math.cos(angle) * 0.72, Math.sin(angle * 1.5) * 0.35, Math.sin(angle) * 0.72);
            blend(shard, 2, 0, 0, 0, FROST, FROST_WHITE, 1.5f);
        }
    }

    void stoneguard(Location c) {
        if(!ok(c))return;
        Location body=c.clone().add(0,1,0);
        ring(body,1.0,40,0,0,EARTH,EARTH_GOLD,1.7f);
        ring(body,1.35,40,Math.PI/2,0,EARTH_GOLD,EARTH,1.3f);
        sphere(body,1.15,58,EARTH,EARTH_GOLD,1.4f);
        puff(Particle.CLOUD,body,30,.65,.8,.65,.06);
        puff(Particle.CRIT,body,18,.55,.7,.55,.08);
        sound(c,Sound.BLOCK_DEEPSLATE_BREAK,.9f,.8f);
        sound(c,Sound.BLOCK_ANVIL_LAND,.45f,1.5f);
    }

    void faultline(Location c) {
        if(!ok(c))return;
        Location crack=c.clone().add(0,.08,0);
        dust(crack,16,.42,.04,.42,EARTH_GOLD,1.6f);
        blend(crack,10,.3,.04,.3,EARTH,EARTH_GOLD,1.4f);
        puff(Particle.CLOUD,crack,9,.35,.12,.35,.035);
        puff(Particle.CRIT,crack,5,.28,.08,.28,.06);
        sound(c,Sound.BLOCK_STONE_BREAK,.16f,.75f);
    }

    void titansGrasp(Location c) {
        if(!ok(c))return;
        ring(c,4,72,0,0,EARTH,EARTH_GOLD,2f);
        ring(c,2.7,56,0,0,EARTH_GOLD,EARTH,1.5f);
        puff(Particle.CLOUD,c,65,2,.35,2,.07);
        puff(Particle.CRIT,c,35,1.8,.5,1.8,.1);
        sound(c,Sound.ENTITY_IRON_GOLEM_ATTACK,1,.6f);
        sound(c,Sound.BLOCK_ANVIL_LAND,.8f,.7f);
        if(!particlesOn()||!plugin.isEnabled())return;
        final Location origin=c.clone();
        start(new BukkitRunnable(){int tick=0;public void run(){
            tick++;
            for(int i=0;i<8;i++){
                double a=i*Math.PI/4+tick*.12;
                double distance=2.8+(i%2)*.7;
                Location pillar=origin.clone().add(Math.cos(a)*distance,0,Math.sin(a)*distance);
                double height=Math.max(.25,Math.sin((tick/10.0)*Math.PI)*(2.2+(i%3)*.45));
                Location top=pillar.clone().add(0,height,0);
                dust(top,7,.18,.12,.18,EARTH_GOLD,1.5f);
                puff(Particle.CLOUD,top,3,.16,.15,.16,.025);
            }
            if(tick>=10)cancel();
        }},1L);
    }
    void seedBloom(Location c){puff(Particle.HAPPY_VILLAGER,c,18,.3,.4,.3,.05);puff(Particle.COMPOSTER,c,18,.3,.3,.3,.03);dust(c,16,.35,.2,.35,NATURE,1.3f);sound(c,Sound.ITEM_CROP_PLANT,.8f,1.2f);}
    void thornShot(Location a,Location b){if(!ok(a)||!ok(b))return;Vector v=b.toVector().subtract(a.toVector());double len=Math.min(24,v.length());if(len<.1)return;v.normalize();for(double d=0;d<len;d+=.4)dust(a.clone().add(v.clone().multiply(d)),2,.03,.03,.03,NATURE,1.3f);puff(Particle.CRIT,b,8,.2,.2,.2,.02);}
    void verdantSanctuary(Location c){ring(c,6,56,0,0,NATURE,NATURE,1.7f);puff(Particle.HAPPY_VILLAGER,c,45,2,1,2,.04);sound(c,Sound.BLOCK_AMETHYST_BLOCK_CHIME,.8f,1.4f);}
    void verdantPulse(Location c){ring(c,6,28,0,0,NATURE,NATURE,1.2f);puff(Particle.COMPOSTER,c,12,2,.4,2,.02);}
    void apexBloom(Location c){ring(c,2.5,44,0,0,NATURE,NATURE,1.8f);puff(Particle.HAPPY_VILLAGER,c.clone().add(0,2,0),55,1,1,1,.06);puff(Particle.CHERRY_LEAVES,c,40,1,1,1,.05);sound(c,Sound.BLOCK_AZALEA_LEAVES_PLACE,1,.7f);}
    void revelation(Location c,double r){ring(c,r,64,0,0,LIGHT,LIGHT,1.8f);puff(Particle.END_ROD,c,55,r*.4,.5,r*.4,.04);sound(c,Sound.BLOCK_BEACON_ACTIVATE,.8f,1.5f);}
    void radiantSanctuary(Location c){ring(c,6,64,0,0,LIGHT,LIGHT,1.7f);sphere(c.clone().add(0,1,0),2.5,48,LIGHT,LIGHT,1.4f);sound(c,Sound.BLOCK_BEACON_POWER_SELECT,.9f,1.4f);}
    void radiantPulse(Location c){ring(c,6,40,0,0,LIGHT,LIGHT,1.2f);puff(Particle.END_ROD,c,10,2,.5,2,.02);}
    void divineReversal(Location c){sphere(c.clone().add(0,1,0),2.5,80,LIGHT,LIGHT,1.7f);ring(c,5,64,0,0,LIGHT,LIGHT,2f);puff(Particle.TOTEM_OF_UNDYING,c,45,1,1,1,.08);sound(c,Sound.ITEM_TOTEM_USE,1,1.2f);}
}
