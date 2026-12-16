package com.anomaly;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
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
    static final Color VOLT_CYAN = Color.fromRGB(75, 255, 230);
    // Pyro palette
    static final Color PYRO_GOLD = Color.fromRGB(255, 205, 65);
    static final Color PYRO_ORANGE = Color.fromRGB(255, 105, 15);
    static final Color PYRO_RED = Color.fromRGB(150, 25, 8);
    // Misc
    static final Color GOLD = Color.fromRGB(255, 215, 90);
    static final Color STORM_GREY = Color.fromRGB(70, 72, 92);
    static final Color ASH_GREY = Color.fromRGB(90, 90, 100);

    private final AnomalyPlugin plugin;

    Fx(AnomalyPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Core helpers
    // ------------------------------------------------------------------

    private boolean particlesOn() {
        return plugin.getConfig().getBoolean("settings.effects.particles-enabled", true);
    }

    private int particleCount(int requested, int limit) {
        if(requested<=0) return 0;
        double density=plugin.getConfig().getDouble("settings.effects.particle-density",1.0);
        if(!Double.isFinite(density)) density=1.0;
        density=Math.max(0.0,Math.min(1.0,density));
        if(density==0.0) return 0;
        return Math.min(limit,Math.max(1,(int)Math.round(requested*density*2.5)));
    }

    private void blockBurst(Location location, Material material, int requested, double spread) {
        if(!particlesOn()||!ok(location)||material==null) return;
        int count=particleCount(requested,120);
        if(count>0) location.getWorld().spawnParticle(Particle.BLOCK,location,count,spread,spread,spread,0,material.createBlockData());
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

    private void start(Player owner, BukkitRunnable task, long period) {
        if (!plugin.isEnabled() || owner == null) return;
        plugin.trackPlayerAbilityTask(owner, task.runTaskTimer(plugin, 0L, period));
    }

    void dust(Location l, int count, double ox, double oy, double oz, Color color, float size) {
        if (!particlesOn() || !ok(l)) return;
        int scaled=particleCount(count,120); if(scaled>0) l.getWorld().spawnParticle(Particle.DUST, l, scaled, ox, oy, oz, 0, new Particle.DustOptions(color, size));
    }

    void blend(Location l, int count, double ox, double oy, double oz, Color from, Color to, float size) {
        if (!particlesOn() || !ok(l)) return;
        int scaled=particleCount(count,120); if(scaled>0) l.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, l, scaled, ox, oy, oz, 0,
                new Particle.DustTransition(from, to, size));
    }

    void puff(Particle particle, Location l, int count, double ox, double oy, double oz, double speed) {
        if (!particlesOn() || !ok(l)) return;
        int scaled=particleCount(count,120); if(scaled>0) l.getWorld().spawnParticle(particle, l, scaled, ox, oy, oz, speed);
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

    void privateSoundLater(final Player player, long delayTicks, final Sound sound, final float volume, final float pitch) {
        if (!plugin.isEnabled() || player == null) return;
        org.bukkit.scheduler.BukkitTask task = Bukkit.getScheduler().runTaskLater(
                plugin, () -> privateSound(player, sound, volume, pitch), Math.max(1L, delayTicks));
        plugin.trackPlayerAbilityTask(player, task);
    }

    // ------------------------------------------------------------------
    // Shapes
    // ------------------------------------------------------------------

    void ring(Location c, double radius, int points, double yOffset, double rotation, Color from, Color to, float size) {
        if (!particlesOn() || !ok(c)) return;
        points=particleCount(points,96);
        if(points==0) return;
        for (int i = 0; i < points; i++) {
            double a = rotation + (Math.PI * 2.0 * i / points);
            Location at = c.clone().add(Math.cos(a) * radius, yOffset, Math.sin(a) * radius);
            blend(at, 1, 0, 0, 0, from, to, size);
        }
    }

    /** A flat ring of particles that fly outward from the center. */
    void outwardRing(Particle particle, Location c, int points, double speed) {
        if (!particlesOn() || !ok(c)) return;
        points=particleCount(points,32);
        if(points==0) return;
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            push(particle, c, Math.cos(a), 0.02, Math.sin(a), speed);
        }
    }

    void sphere(Location c, double radius, int points, Color from, Color to, float size) {
        if (!particlesOn() || !ok(c)) return;
        points=particleCount(points,96);
        if(points==0) return;
        for (int i = 0; i < points; i++) {
            double u = rnd() * 2.0 - 1.0;
            double a = rnd() * Math.PI * 2.0;
            double r = Math.sqrt(Math.max(0.0, 1.0 - u * u));
            Location at = c.clone().add(Math.cos(a) * r * radius, u * radius, Math.sin(a) * r * radius);
            blend(at, 1, 0, 0, 0, from, to, size);
        }
    }

    /** An expanding ground shockwave ring. */
    void shockwave(Location center, double maxRadius, int ticks, Color from, Color to, Particle outward) {
        shockwave(null, center, maxRadius, ticks, from, to, outward);
    }

    void shockwave(Player owner, Location center, final double maxRadius, final int ticks, final Color from, final Color to, final Particle outward) {
        if (!particlesOn() || !ok(center) || !plugin.isEnabled()) return;
        final Location c = center.clone();
        final int total = Math.max(1, ticks);
        BukkitRunnable animation = new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = maxRadius * t / total;
                boolean addOutward = outward != null && t % 2 == 0;
                int points = Math.min(addOutward ? 8 : 14, Math.max(3, (int) (r * 12.0)));
                ring(c, r, points, 0.12, t * 0.25, from, to, 1.35f);
                if (addOutward) outwardRing(outward, c.clone().add(0, 0.15, 0), 3, 0.12);
                if (t >= total) cancel();
            }
        };
        if (owner == null) start(animation, 1L);
        else start(owner, animation, 1L);
    }

    /**
     * Short, layered impact animation used to make ability activations read clearly in combat.
     * Cosmetic only: it never changes damage, movement, blocks, cooldowns, or player state.
     */
    private void cinematicImpact(final Location center, final double radius,
                                 final Color primary, final Color accent, final Particle particle) {
        if (!particlesOn() || !ok(center) || !plugin.isEnabled()) return;
        final Location origin = center.clone();
        start(new BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                tick++;
                double progress = tick / 8.0;
                double expanding = Math.max(0.35, radius * progress);
                ring(origin.clone().add(0, 0.12 + progress * 0.35, 0), expanding,
                        28, 0, tick * 0.12, primary, accent, 1.25f);
                if (tick <= 5) {
                    double angle = tick * 0.9;
                    for (int strand = 0; strand < 3; strand++) {
                        double a = angle + strand * (Math.PI * 2.0 / 3.0);
                        Location point = origin.clone().add(Math.cos(a) * (0.45 + progress),
                                0.35 + tick * 0.42, Math.sin(a) * (0.45 + progress));
                        blend(point, 2, 0.04, 0.06, 0.04, primary, accent, 1.35f);
                    }
                }
                if (tick == 1 || tick == 4 || tick == 8) {
                    outwardRing(particle, origin.clone().add(0, 0.2, 0), 20, 0.13 + progress * 0.08);
                }
                if (tick == 8) {
                    puff(particle, origin.clone().add(0, 0.5, 0), 36,
                            radius * 0.28, 0.55, radius * 0.28, 0.08);
                    cancel();
                }
            }
        }, 1L);
    }

    /** A rising two-strand spiral that follows the player. */
    void helix(final Player player, final int ticks, final double radius, final double height,
               final Color from, final Color to, final Particle accent) {
        if (!particlesOn() || player == null || !plugin.isEnabled()) return;
        final int total = Math.max(1, ticks);
        start(player, new BukkitRunnable() {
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
                // Two fine strands keep this continuous effect within its particle budget.
                for (int strand = 0; strand < 2; strand++) {
                    double a = t * 0.55 + strand * Math.PI;
                    Location at = base.clone().add(Math.cos(a) * radius, progress * height, Math.sin(a) * radius);
                    blend(at, 1, 0.03, 0.03, 0.03, from, to, 1.25f);
                }
                if (t >= total) cancel();
            }
        }, 1L);
    }

    /** A jagged vertical bolt that ends at the given ground location. */
    void skyBolt(Location ground) {
        if (!particlesOn() || !ok(ground)) return;
        double height = 20.0;
        double step = 1.6;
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
        if ("VOID".equals(anomaly)) return VOID_LIGHT;
        if ("AIR".equals(anomaly)) return AIR_WHITE;
        if ("PYRO".equals(anomaly)) return PYRO_ORANGE;
        if ("FROST".equals(anomaly)) return FROST;
        if ("EARTH".equals(anomaly)) return EARTH;
        if ("NATURE".equals(anomaly)) return NATURE;
        if ("LIGHT".equals(anomaly)) return LIGHT;
        return VOLT_YELLOW;
    }

    private static Color themeSecondary(String anomaly) {
        if ("VOID".equals(anomaly)) return VOID_DARK;
        if ("AIR".equals(anomaly)) return AIR_SKY;
        if ("PYRO".equals(anomaly)) return PYRO_GOLD;
        if ("FROST".equals(anomaly)) return Color.WHITE;
        if ("EARTH".equals(anomaly)) return Color.fromRGB(85,65,48);
        if ("NATURE".equals(anomaly)) return Color.fromRGB(140,255,135);
        if ("LIGHT".equals(anomaly)) return Color.WHITE;
        return VOLT_CYAN;
    }

    private static Particle themeParticle(String anomaly) {
        if ("VOID".equals(anomaly)) return Particle.REVERSE_PORTAL;
        if ("AIR".equals(anomaly)) return Particle.CLOUD;
        if ("PYRO".equals(anomaly)) return Particle.FLAME;
        if ("FROST".equals(anomaly)) return Particle.SNOWFLAKE;
        if ("EARTH".equals(anomaly)) return Particle.POOF;
        if ("NATURE".equals(anomaly)) return Particle.HAPPY_VILLAGER;
        if ("LIGHT".equals(anomaly)) return Particle.END_ROD;
        return Particle.ELECTRIC_SPARK;
    }

    // ------------------------------------------------------------------
    // Progression / roller (sounds here are private to the player)
    // ------------------------------------------------------------------

    void stageUp(Player p, int stage) {
        Location body = p.getLocation().add(0, 1, 0);
        Color from = stage >= 3 ? GOLD : AIR_TEAL;
        Color to = stage >= 3 ? VOID_LIGHT : VOLT_WHITE;
        helix(p, 24, 1.0, 2.4, from, to, Particle.END_ROD);
        shockwave(p, p.getLocation(), stage >= 3 ? 5.5 : 4.0, 8, from, to, Particle.END_ROD);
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
        shockwave(p, p.getLocation(), 3.0, 6, ASH_GREY, VOID_DARK, Particle.SMOKE);
        privateSound(p, Sound.ENTITY_WITHER_HURT, 0.7f, 0.7f);
        privateSoundLater(p, 5, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 0.7f);
    }

    void assigned(Player p, String anomaly) {
        Color a = themePrimary(anomaly);
        Color b = themeSecondary(anomaly);
        Location body = p.getLocation().add(0, 1, 0);
        helix(p, 20, 1.1, 2.2, a, b, themeParticle(anomaly));
        shockwave(p, p.getLocation(), 4.5, 8, a, b, themeParticle(anomaly));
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
            case "LUCK" -> Color.fromRGB(255, 190, 55);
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
                cinematicImpact(center, 3.8, VOID_LIGHT, VOID_DARK, Particle.PORTAL);
        if (!ok(center)) return;
        Location ground = center.clone().add(0, -0.85, 0);
        // Black hole core
        dust(center, 90, 0.8, 0.85, 0.8, VOID_MID, 1.5f);
        dust(center, 90, 0.8, 0.85, 0.8, VOID_DARK, 1.4f);
        puff(Particle.SMOKE, center, 24, 0.5, 0.6, 0.5, 0.05);
        puff(Particle.REVERSE_PORTAL, center, 36, 0.7, 0.8, 0.7, 0.2);
        puff(Particle.SQUID_INK,center,18,0.45,0.5,0.45,0.04);
        puff(Particle.SCULK_SOUL,center,14,0.35,0.45,0.35,0.02);
        for(int i=0;i<8;i++){double a=Math.PI*2*i/8;Location edge=center.clone().add(Math.cos(a)*2.2,Math.sin(a)*0.8,Math.sin(a)*2.2);Vector inward=center.toVector().subtract(edge.toVector());if(inward.lengthSquared()>1.0E-8){inward.normalize();push(Particle.SQUID_INK,edge,inward.getX(),inward.getY(),inward.getZ(),0.22);}}
        sphere(center, 1.8, 32, VOID_DARK, VOID_LIGHT, 1.4f);
        if(particlesOn()&&plugin.isEnabled()) start(new BukkitRunnable(){int t=0;public void run(){t++;double radius=5.0*(1.0-(double)t/8.0);ring(ground,Math.max(.15,radius),4,0.08,t*.18,VOID_DARK,VOID_LIGHT,1.35f);if(t>=8)cancel();}},1L);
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
                for (int strand = 0; strand < 2; strand++) {
                    double a = t * 0.7 + strand * Math.PI;
                    Location at = c.clone().add(Math.cos(a) * r, -0.8 + t * 0.2, Math.sin(a) * r);
                    blend(at, 1, 0.03, 0.03, 0.03, VOID_DARK, VOID_LIGHT, 1.3f);
                    puff(Particle.REVERSE_PORTAL, at, 1, 0.02, 0.02, 0.02, 0.0);
                }
                if (t >= 12) cancel();
            }
        }, 1L);
    }

    void voidStepOut(final Location old) {
        if (!ok(old)) return;
        final Location c = old.clone().add(0, 0.9, 0);
        puff(Particle.PORTAL,c,20,0.5,0.8,0.5,0.1);
        puff(Particle.REVERSE_PORTAL, c, 30, 0.5, 1.0, 0.5, 0.1);
        dust(c, 30, 0.5, 0.9, 0.5, VOID_DARK, 1.5f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = Math.max(0.2, 1.5 - t * 0.28);
                ring(old, r, 2, 0.1 + t * 0.3, t * 0.8, VOID_DARK, VOID_LIGHT, 1.2f);
                if (t >= 5) cancel();
            }
        }, 1L);
    }

    void voidStepIn(Location dest) {
        if (!ok(dest)) return;
        Location c = dest.clone().add(0, 0.9, 0);
        puff(Particle.PORTAL, c, 70, 0.5, 1.0, 0.5, 0.1);
        sphere(c, 1.4, 45, VOID_DARK, VOID_LIGHT, 1.3f);
        shockwave(dest, 3.5, 6, VOID_DARK, VOID_LIGHT, Particle.REVERSE_PORTAL);
    }

    void voidStepTrail(Location from, Location to) {
        if (!particlesOn() || !ok(from) || !ok(to) || !from.getWorld().equals(to.getWorld())) return;
        Vector span = to.toVector().subtract(from.toVector());
        double length = span.length();
        if (length < 0.5 || length > 64.0) return;
        Vector dir = span.clone().multiply(1.0 / length);
        for (double d = 0.0; d <= length; d += 0.45) {
            Location at = from.clone().add(dir.clone().multiply(d)).add(0, 0.95, 0);
            blend(at, 1, 0.12, 0.2, 0.12, VOID_DARK, VOID_LIGHT, 1.2f);
            if (rnd() < 0.35) puff(Particle.REVERSE_PORTAL, at, 1, 0.1, 0.15, 0.1, 0.02);
        }
    }

    void domainStart(Location origin, int radius) {
        if (!ok(origin)) return;
        shockwave(origin, radius + 1.0, 12, VOID_DARK, VOID_LIGHT, Particle.REVERSE_PORTAL);
        puff(Particle.PORTAL, origin.clone().add(0, 2, 0), 180, 3.5, 2.5, 3.5, 0.12);
        sphere(origin.clone().add(0, 2, 0), 3.5, 60, VOID_DARK, VOID_LIGHT, 1.5f);
        puff(Particle.SCULK_SOUL,origin.clone().add(0,1,0),24,1.2,1.0,1.2,0.02);
        ring(origin,Math.max(2,radius),32,0.08,0,VOID_DARK,VOID_LIGHT,1.6f);
        if(particlesOn()&&plugin.isEnabled()) start(new BukkitRunnable(){int t=0;public void run(){t++;for(int i=0;i<2;i++){double a=t*.55+i*Math.PI;Location at=origin.clone().add(Math.cos(a)*radius*.65,t*.35,Math.sin(a)*radius*.65);puff(Particle.SCULK_SOUL,at,1,0,0,0,.01);}if(t>=12)cancel();}},1L);
        sound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6f, 0.6f);
        sound(origin, Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.5f, 0.6f);
    }

    void domainSphereLayer(World world, double centerX, double centerY, double centerZ, int radius, int blockY) {
        if (!particlesOn() || world == null) return;
        double dy = (blockY + 0.5) - centerY;
        double ringRadiusSquared = radius * radius - dy * dy;
        if (ringRadiusSquared <= 0) return;
        double ringRadius = Math.sqrt(ringRadiusSquared);
        int points = Math.max(8, (int) Math.ceil(2.0 * Math.PI * ringRadius / 1.8));
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            double x = centerX + Math.cos(angle) * ringRadius;
            double z = centerZ + Math.sin(angle) * ringRadius;
            domainWallPoint(world, x, blockY + 0.5, z);
        }
    }

    private void domainWallPoint(World world, double x, double y, double z) {
        Location at = new Location(world, x, y, z);
        blend(at, 1, 0.25, 0.25, 0.25, VOID_DARK, VOID_LIGHT, 1.4f);
        if (rnd() < 0.25) puff(Particle.REVERSE_PORTAL, at, 1, 0.2, 0.2, 0.2, 0.02);
    }

    void domainSeal(Location center) {
        if (!ok(center)) return;
        sphere(center.clone().add(0, 3, 0), 4.5, 90, VOID_DARK, VOID_LIGHT, 1.6f);
        puff(Particle.SMOKE, center.clone().add(0, 3, 0), 80, 3.0, 3.0, 3.0, 0.03);
        shockwave(center, 8.0, 10, VOID_DARK, VOID_LIGHT, Particle.SMOKE);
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
        sphere(at, 1.4, 30, VOID_DARK, VOID_LIGHT, 1.2f);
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
        puff(Particle.CLOUD, at, 16, 0.4, 0.2, 0.4, 0.05);
        puff(Particle.POOF,at.clone().add(0,-.2,0),4,.2,.08,.2,.02);
        puff(Particle.GUST_EMITTER_SMALL,at.clone().add(0,-.25,0),1,0,0,0,0);
        outwardRing(Particle.CLOUD, at.clone().add(0, 0.1, 0), 8, 0.18);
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
        blend(c, 2, 0.3, 0.35, 0.3, AIR_WHITE, AIR_SKY, 1.3f);
        puff(Particle.CLOUD, c, 2, 0.25, 0.3, 0.25, 0.02);
        puff(Particle.WHITE_ASH, c, 2, 0.2, 0.25, 0.2, 0.01);
        for (int strand = 0; strand < 2; strand++) {
            double a = tick * 1.2 + strand * Math.PI;
            Location at = c.clone().add(Math.cos(a) * 0.7, Math.sin(a) * 0.5, Math.sin(a) * 0.7);
            blend(at, 1, 0, 0, 0, AIR_TEAL, AIR_WHITE, 1.1f);
        }
    }

    void galeBurst(Location center, double radius) {        cinematicImpact(center, radius, AIR_WHITE, AIR_TEAL, Particle.CLOUD);

        if (!ok(center)) return;
        Location ground = center.clone().add(0, -0.8, 0);
        puff(Particle.CLOUD, center, 32, radius / 2.4, 0.7, radius / 2.4, 0.07);
        puff(Particle.GUST_EMITTER_LARGE,ground,1,0,0,0,0);
        puff(Particle.GUST,center,4,radius/2.5,.25,radius/2.5,.04);
        puff(Particle.SWEEP_ATTACK, center, 8, radius / 2.5, 0.45, radius / 2.5, 0);
        shockwave(ground, radius, 7, AIR_WHITE, AIR_SKY, Particle.CLOUD);
        ring(center, radius * 0.7, 4, 0.15, 0.0, AIR_TEAL, AIR_WHITE, 1.2f);
        sphere(center, radius * 0.45, 40, AIR_WHITE, AIR_SKY, 1.3f);
        sound(center, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 1.3f);
    }

    void tempestLaunch(Location at) {
        if (!ok(at)) return;
        puff(Particle.CLOUD, at, 24, 0.5, 0.2, 0.5, 0.12);
        puff(Particle.GUST_EMITTER_SMALL,at.clone().add(0,.1,0),1,0,0,0,0);
        outwardRing(Particle.CLOUD, at.clone().add(0, 0.1, 0), 8, 0.22);
        shockwave(at, 3.5, 5, AIR_WHITE, AIR_SKY, null);
        sound(at, Sound.ENTITY_BAT_TAKEOFF, 0.8f, 0.7f);
    }

    void tempestTrail(Location at, int tick) {
        if (!ok(at)) return;
        puff(Particle.CLOUD, at, 1, 0.22, 0.25, 0.22, 0.02);
        Location strand = at.clone().add(Math.cos(tick * 0.9) * 0.8,
                0.6 + Math.sin(tick * 0.5) * 0.3, Math.sin(tick * 0.9) * 0.8);
        blend(strand, 1, 0, 0, 0, AIR_WHITE, AIR_SKY, 1.3f);
    }

    void tempestImpact(final Player owner, final Location center, final double radius) {        cinematicImpact(center, radius, AIR_WHITE, AIR_TEAL, Particle.GUST);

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
        start(owner, new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (owner == null || !owner.isOnline() || owner.isDead()
                        || !owner.getWorld().equals(center.getWorld())) {
                    cancel();
                    return;
                }
                t++;
                // The primary shockwave is already running; keep the rising wind to two particles per tick.
                double a = t * 0.8;
                Location at = center.clone().add(Math.cos(a), t * 0.35, Math.sin(a));
                blend(at, 1, 0.05, 0.05, 0.05, AIR_WHITE, AIR_SKY, 1.4f);
                puff(Particle.GUST, at, 1, 0, 0, 0, .01);
                if (t >= 10) cancel();
            }
        }, 1L);
    }

    void airLandingBurst(Location center, double radius) {        cinematicImpact(center, radius, AIR_SKY, AIR_WHITE, Particle.CLOUD);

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
        dust(body,3+stacks,.2,.25,.2,VOLT_YELLOW,1.15f);
        int points = 3 + stacks;
        double offset = rnd() * Math.PI * 2.0;
        for (int i = 0; i < points; i++) {
            double a = offset + Math.PI * 2.0 * i / points;
            Location at = body.clone().add(Math.cos(a) * 0.65, rnd(0.6), Math.sin(a) * 0.65);
            blend(at, 1, 0, 0, 0, VOLT_YELLOW, VOLT_CYAN, 1.0f);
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

    void arcShield(Player owner, Location body) {
        if (!ok(body) || owner == null) return;
        sphere(body, 1.15, 55, VOLT_BLUE, VOLT_WHITE, 1.1f);
        puff(Particle.ELECTRIC_SPARK, body, 28, 0.55, 0.6, 0.55, 0.08);
        ring(body, 1.1, 24, 0.0, 0.0, VOLT_YELLOW, VOLT_CYAN, 1.1f);
        if(particlesOn()&&plugin.isEnabled()) start(owner,new BukkitRunnable(){int t=0;public void run(){if(!owner.isOnline()||owner.isDead()){cancel();return;}t++;for(int i=0;i<8;i++){double a=t*.32+i*Math.PI/4;Location at=body.clone().add(Math.cos(a)*1.25,Math.sin(t*.3)*.25,Math.sin(a)*1.25);puff(Particle.ELECTRIC_SPARK,at,1,0,0,0,.01);}if(t>=12)cancel();}},1L);
        sound(body, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.8f);
    }

    void overload(Location at) {        cinematicImpact(at, 2.8, VOLT_YELLOW, VOLT_CYAN, Particle.ELECTRIC_SPARK);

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
        Location trail = c.clone().add(rnd(0.5), rnd(0.6), rnd(0.5));
        blend(trail, 1, 0, 0, 0, VOLT_BLUE, accent, 1.2f);
        puff(Particle.ELECTRIC_SPARK, c, 1, 0.45, 0.55, 0.45, 0.1);
    }

    /** Lighter version for rapid barrages such as Godstrike. */
    void strikeImpactLite(Location ground) {        cinematicImpact(ground, 2.6, VOLT_BLUE, VOLT_WHITE, Particle.ELECTRIC_SPARK);

        if (!ok(ground)) return;
        skyBolt(ground);
        Location lift = ground.clone().add(0, 0.2, 0);
        puff(Particle.ELECTRIC_SPARK, lift, 40, 0.7, 0.5, 0.7, 0.12);
        dust(lift, 12, 0.6, 0.4, 0.6, VOLT_BLUE, 1.3f);
        outwardRing(Particle.ELECTRIC_SPARK, lift, 12, 0.25);
        sound(ground, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.4f);
    }

    void strikeImpact(Location ground, double radius) {        cinematicImpact(ground, Math.max(2.0, radius), VOLT_BLUE, VOLT_YELLOW, Particle.ELECTRIC_SPARK);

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
        for (int i = 0; i < 24; i++) {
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
        puff(Particle.EXPLOSION,center.clone().add(0,1,0),1,0,0,0,0);
        for(double y=0;y<=18;y+=2) puff(Particle.ELECTRIC_SPARK,center.clone().add(0,y,0),1,.08,.08,.08,.04);
        shockwave(center,Math.max(2,radius),10,VOLT_YELLOW,VOLT_CYAN,Particle.ELECTRIC_SPARK);
        puff(Particle.ELECTRIC_SPARK, center.clone().add(0, 1, 0), 36, 1.5, 1.5, 1.5, 0.2);
        sphere(center.clone().add(0, 1.2, 0), 2.2, 36, VOLT_YELLOW, VOLT_CYAN, 1.5f);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.6f);
        sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        start(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                // The opening shockwave already supplies the large ring; keep the charge spiral light.
                for (int strand = 0; strand < 2; strand++) {
                    double a = t * 0.6 + strand * (Math.PI * 2.0 / 3.0);
                    Location at = center.clone().add(Math.cos(a) * 1.4, t * 0.25, Math.sin(a) * 1.4);
                    blend(at, 1, 0.05, 0.05, 0.05, VOLT_YELLOW, VOLT_WHITE, 1.4f);
                }
                if (t >= 16) cancel();
            }
        }, 1L);
    }

    // ------------------------------------------------------------------
    // Pyro
    // ------------------------------------------------------------------

    void pyroFlameBurst(Location from, Location to) {        cinematicImpact(to, 2.2, PYRO_GOLD, PYRO_ORANGE, Particle.FLAME);

        if (!ok(from) || !ok(to) || !from.getWorld().equals(to.getWorld())) return;
        Vector span = to.toVector().subtract(from.toVector());
        double rawLength = span.length();
        if (!Double.isFinite(rawLength) || rawLength < 0.1) return;
        double length = Math.min(40.0, rawLength);
        Vector direction = span.clone().normalize();
        for (double d = 0.0; d <= length; d += 2.0) {
            Location point = from.clone().add(direction.clone().multiply(d));
            puff(Particle.FLAME, point, 1, 0.10, 0.10, 0.10, 0.015);
            if (((int) (d * 10)) % 3 == 0) {
                blend(point, 1, 0.08, 0.08, 0.08, PYRO_GOLD, PYRO_RED, 1.25f);
                puff(Particle.SMOKE, point, 1, 0.06, 0.06, 0.06, 0.01);
            }
        }
        puff(Particle.FLAME, to, 24, 0.45, 0.55, 0.45, 0.08);
        puff(Particle.SMALL_FLAME,to,10,.35,.45,.35,.04);
        puff(Particle.LAVA, to, 12, 0.35, 0.35, 0.35, 0.02);
        sphere(to, 0.9, 32, PYRO_GOLD, PYRO_RED, 1.25f);
        sound(to, Sound.ITEM_FIRECHARGE_USE, 0.8f, 0.8f);
    }

    void pyroMagmaEruption(final Location center, final double radius) {        cinematicImpact(center, radius, PYRO_GOLD, PYRO_RED, Particle.FLAME);

        if (!ok(center)) return;
        Location ground = center.clone().add(0, 0.15, 0);
        ring(ground, radius, 48, 0.0, 0.0, PYRO_GOLD, PYRO_RED, 1.5f);
        puff(Particle.LAVA, ground, 30, radius * 0.45, 0.15, radius * 0.45, 0.02);
        puff(Particle.LARGE_SMOKE,ground,10,radius*.4,.2,radius*.4,.02);
        puff(Particle.SMOKE, ground, 18, radius * 0.4, 0.2, radius * 0.4, 0.025);
        sound(center, Sound.BLOCK_LAVA_POP, 1.0f, 0.65f);
        if (!particlesOn() || !plugin.isEnabled()) return;
        final Location origin = center.clone();
        start(new BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                tick++;
                if (tick == 3) shockwave(origin, radius, 4, PYRO_GOLD, PYRO_RED, Particle.FLAME);
                // Do not overlap the eruption columns with the expanding shockwave.
                if (tick < 3 || tick >= 7) {
                    for (int column = tick % 4; column < 7; column += 4) {
                        double angle = (Math.PI * 2.0 * column / 7.0) + tick * 0.12;
                        double distance = column == 0 ? 0.0 : radius * (0.35 + 0.08 * (column % 3));
                        Location base = origin.clone().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                        double height = Math.max(0.2, (4.2 - tick * 0.35) * (column == 0 ? 1.0 : 0.72));
                        Location top = base.clone().add(0, height, 0);
                        puff(Particle.FLAME, top, 1, 0.22, 0.28, 0.22, 0.04);
                        puff(Particle.LAVA, top, 1, 0.16, 0.2, 0.16, 0.015);
                    }
                }
                if (tick >= 9) cancel();
            }
        }, 1L);
    }

    void pyroMeteorCrash(final Location center, final double radius) {        cinematicImpact(center, radius * 1.2, PYRO_GOLD, PYRO_RED, Particle.FLAME);

        if (!ok(center)) return;
        Location core = center.clone().add(0, 0.3, 0);
        puff(Particle.EXPLOSION,core,1,0,0,0,0);
        puff(Particle.EXPLOSION_EMITTER, core, 1, 0, 0, 0, 0);
        puff(Particle.FLAME, core, 36, radius * 0.45, 0.7, radius * 0.45, 0.09);
        puff(Particle.SMALL_FLAME,core,18,radius*.38,.5,radius*.38,.05);
        puff(Particle.LAVA, core, 30, radius * 0.38, 0.45, radius * 0.38, 0.04);
        puff(Particle.LARGE_SMOKE,core,16,radius*.42,.65,radius*.42,.035);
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
                double angle = tick * 0.55;
                Location ember = origin.clone().add(Math.cos(angle) * currentRadius, 0.5 + tick * 0.28,
                        Math.sin(angle) * currentRadius);
                blend(ember, 1, 0.12, 0.18, 0.12, PYRO_GOLD, PYRO_RED, 1.35f);
                puff(Particle.FLAME, ember, 1, 0.12, 0.16, 0.12, 0.025);
                if (tick % 3 == 0 && tick > 8) puff(Particle.SMOKE, origin.clone().add(0, tick * 0.18, 0),
                        1, radius * 0.3, 0.15, radius * 0.3, 0.01);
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

    private static final Color FROST=Color.fromRGB(100,220,255), EARTH=Color.fromRGB(145,105,65), NATURE=Color.fromRGB(65,205,95), LIGHT=Color.fromRGB(255,240,150);

    // Luck anomaly visual effects — gold roulette / coin identity. Cosmetic only.
    void luckLoadedShot(Location from, Location to, int bounce) {
        if (!ok(from) || !ok(to) || !from.getWorld().equals(to.getWorld())) return;
        Vector span = to.toVector().subtract(from.toVector());
        double length = Math.min(32.0, span.length());
        if (length < 0.1) return;
        Vector direction = span.normalize();
        Vector side = new Vector(-direction.getZ(), 0, direction.getX());
        for (double d = 0; d <= length; d += 0.45) {
            Location point = from.clone().add(direction.clone().multiply(d));
            double wobble = Math.sin(d * 1.4 + bounce) * 0.12;
            dust(point.clone().add(side.clone().multiply(wobble)), 1, 0, 0, 0, GOLD, 1.25f);
            if (((int)(d * 10)) % 4 == 0) puff(Particle.FIREWORK, point, 1, .03, .03, .03, .01);
        }
        ring(to, .75 + bounce * .12, 20, .2, bounce * .4, GOLD, PYRO_GOLD, 1.1f);
        puff(Particle.CRIT, to, 12, .3, .4, .3, .08);
    }

    void luckFatesGamble(Location center, double radius, int outcome) {
        if (!ok(center)) return;
        Color result = outcome == 0 ? Color.fromRGB(225, 85, 85)
                : outcome == 1 ? Color.fromRGB(255, 225, 80) : Color.fromRGB(110, 255, 150);
        for (int layer = 0; layer < 3; layer++)
            ring(center.clone().add(0, .15 + layer * .35, 0), radius * (.55 + layer * .18),
                    36, 0, layer * .7, GOLD, result, 1.35f);
        sphere(center.clone().add(0, 1, 0), radius * .45, 55, GOLD, result, 1.3f);
        cinematicImpact(center, radius, GOLD, result, Particle.FIREWORK);
        sound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, outcome == 1 ? 1.9f : 1.15f);
    }

    void luckJackpot(Location center, double radius, int pulse, boolean finalBurst) {
        if (!ok(center)) return;
        double rotation = pulse * .42;
        ring(center.clone().add(0, 2.3, 0), radius, 48, 0, rotation, GOLD, PYRO_GOLD, 1.5f);
        ring(center.clone().add(0, 1.1, 0), radius * .72, 36, 0, -rotation, GOLD, Color.WHITE, 1.25f);
        if (finalBurst) {
            cinematicImpact(center, radius * 1.2, GOLD, Color.fromRGB(255, 245, 160), Particle.FIREWORK);
            puff(Particle.TOTEM_OF_UNDYING, center.clone().add(0, 1, 0), 55,
                    radius * .4, 1, radius * .4, .12);
            sound(center, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
        } else {
            for (int i = 0; i < 6; i++) {
                double a = rotation + i * Math.PI / 3;
                Location coin = center.clone().add(Math.cos(a) * radius, 1.2 + Math.sin(a * 2) * .35,
                        Math.sin(a) * radius);
                puff(Particle.FIREWORK, coin, 2, .08, .08, .08, .025);
                dust(coin, 2, .04, .04, .04, GOLD, 1.3f);
            }
        }
    }


    void rimebrand(Location l,int n){dust(l,14+n*3,.3,.4,.3,FROST,1.3f);ring(l,.6+n*.08,24,0,0,FROST,FROST,1.2f);puff(Particle.SNOWFLAKE,l,10+n*2,.25,.3,.25,.03);}
    void rimebrandShatter(Location l){puff(Particle.SNOWFLAKE,l,65,.8,.8,.8,.1);ring(l,2.2,42,0,0,FROST,FROST,1.7f);sound(l,Sound.BLOCK_GLASS_BREAK,1,.6f);}
    void crystalShot(Location a,Location b){if(!ok(a)||!ok(b))return;Vector v=b.toVector().subtract(a.toVector());double rawLength=v.length();if(!Double.isFinite(rawLength)||rawLength<.1)return;double len=Math.min(30,rawLength);v.normalize();for(double d=0;d<len;d+=.35)dust(a.clone().add(v.clone().multiply(d)),3,.03,.03,.03,FROST,1.4f);puff(Particle.SNOWFLAKE,b,18,.25,.3,.25,.04);sound(b,Sound.BLOCK_AMETHYST_BLOCK_CHIME,.7f,1.6f);}
    void glacialWarning(Location c,double r){
        cinematicImpact(c, r, FROST, Color.WHITE, Particle.SNOWFLAKE);ring(c,r,56,0,0,FROST,FROST,1.5f);puff(Particle.SNOWFLAKE,c,70,r*.4,.4,r*.4,.04);}
    void glacialImpact(Location c){
        cinematicImpact(c, 2.8, FROST, Color.WHITE, Particle.SNOWFLAKE);puff(Particle.SNOWFLAKE,c,32,.7,.8,.7,.1);dust(c,20,.6,.7,.6,Color.fromRGB(205,240,255),1.2f);blockBurst(c,Material.ICE,8,.45);blockBurst(c,Material.PACKED_ICE,6,.35);blockBurst(c,Material.BLUE_ICE,6,.25);puff(Particle.END_ROD,c,18,.4,.5,.4,.08);ring(c,2.4,32,0,0,FROST,Color.WHITE,1.6f);sound(c,Sound.BLOCK_GLASS_BREAK,1,.5f);}
    void stoneguard(Location c){
        cinematicImpact(c, 1.8, EARTH, Color.fromRGB(205,165,110), Particle.CLOUD);ring(c,1.3,32,0,0,EARTH,EARTH,1.6f);blockBurst(c,Material.STONE,12,.45);blockBurst(c,Material.DEEPSLATE,8,.35);puff(Particle.POOF,c,12,.6,.8,.6,.05);dust(c,10,.4,.5,.4,EARTH,1.4f);sound(c,Sound.BLOCK_DEEPSLATE_BREAK,.9f,.8f);}
    void faultline(Location c){
        cinematicImpact(c, 2.5, EARTH, Color.fromRGB(205,165,110), Particle.CLOUD);dust(c,12,.4,.08,.4,EARTH,1.5f);blockBurst(c,Material.DIRT,8,.35);blockBurst(c,Material.DEEPSLATE,6,.25);puff(Particle.POOF,c,8,.3,.15,.3,.03);}
    void titansGrasp(Location c){
        cinematicImpact(c, 4.5, EARTH, Color.fromRGB(205,165,110), Particle.CLOUD);ring(c,4,40,0,0,EARTH,EARTH,2f);blockBurst(c,Material.STONE,16,1.2);blockBurst(c,Material.DIRT,12,.9);blockBurst(c,Material.DEEPSLATE,12,.7);puff(Particle.POOF,c,18,2,.3,2,.06);dust(c,16,1,.3,1,EARTH,1.6f);sound(c,Sound.ENTITY_IRON_GOLEM_ATTACK,1,.6f);}
    void seedBloom(Location c){
        cinematicImpact(c, 2.2, NATURE, Color.fromRGB(190,255,150), Particle.CHERRY_LEAVES);puff(Particle.HAPPY_VILLAGER,c,18,.3,.4,.3,.05);puff(Particle.SPORE_BLOSSOM_AIR,c,12,.3,.4,.3,.03);puff(Particle.COMPOSTER,c,18,.3,.3,.3,.03);dust(c,16,.35,.2,.35,NATURE,1.3f);sound(c,Sound.ITEM_CROP_PLANT,.8f,1.2f);}
    void thornShot(Location a,Location b){if(!ok(a)||!ok(b))return;Vector v=b.toVector().subtract(a.toVector());double rawLength=v.length();if(!Double.isFinite(rawLength)||rawLength<.1)return;double len=Math.min(24,rawLength);v.normalize();for(double d=0;d<len;d+=.4)dust(a.clone().add(v.clone().multiply(d)),2,.03,.03,.03,NATURE,1.3f);puff(Particle.CRIT,b,8,.2,.2,.2,.02);}
    void verdantSanctuary(Location c){
        cinematicImpact(c, 6.5, NATURE, Color.fromRGB(190,255,150), Particle.CHERRY_LEAVES);ring(c,6,56,0,0,NATURE,NATURE,1.7f);puff(Particle.HAPPY_VILLAGER,c,45,2,1,2,.04);sound(c,Sound.BLOCK_AMETHYST_BLOCK_CHIME,.8f,1.4f);}
    void verdantPulse(Location c){ring(c,6,24,0,0,NATURE,Color.fromRGB(160,255,150),1.2f);puff(Particle.COMPOSTER,c,8,2,.4,2,.02);puff(Particle.HEART,c.clone().add(0,1,0),3,1,.3,1,.01);puff(Particle.SPORE_BLOSSOM_AIR,c,5,1,.3,1,.01);}
    void apexBloom(Location c){
        cinematicImpact(c, 3.2, NATURE, Color.fromRGB(190,255,150), Particle.CHERRY_LEAVES);ring(c,2.5,44,0,0,NATURE,NATURE,1.8f);puff(Particle.HAPPY_VILLAGER,c.clone().add(0,2,0),55,1,1,1,.06);puff(Particle.CHERRY_LEAVES,c,40,1,1,1,.05);sound(c,Sound.BLOCK_AZALEA_LEAVES_PLACE,1,.7f);}
    void revelation(Location c,double r){
        cinematicImpact(c, r, Color.WHITE, LIGHT, Particle.END_ROD);ring(c,r,40,0,0,Color.WHITE,LIGHT,1.8f);blend(c,24,r*.25,.5,r*.25,Color.WHITE,LIGHT,1.4f);puff(Particle.END_ROD,c,32,r*.4,.5,r*.4,.04);puff(Particle.ENCHANT,c,24,r*.4,.7,r*.4,.03);sound(c,Sound.BLOCK_BEACON_ACTIVATE,.8f,1.5f);}
    void radiantSanctuary(Location c){
        cinematicImpact(c, 6.5, Color.WHITE, LIGHT, Particle.END_ROD);ring(c,6,40,0,0,Color.WHITE,LIGHT,1.7f);sphere(c.clone().add(0,1,0),2.5,36,Color.WHITE,LIGHT,1.4f);puff(Particle.FIREWORK,c.clone().add(0,1,0),16,1.5,1.5,1.5,.04);puff(Particle.ENCHANT,c,18,2,.8,2,.03);sound(c,Sound.BLOCK_BEACON_POWER_SELECT,.9f,1.4f);}
    void radiantPulse(Location c){ring(c,6,40,0,0,LIGHT,LIGHT,1.2f);puff(Particle.END_ROD,c,10,2,.5,2,.02);}
    void divineReversal(Location c){
        cinematicImpact(c, 5.5, Color.WHITE, LIGHT, Particle.TOTEM_OF_UNDYING);sphere(c.clone().add(0,1,0),2.5,40,Color.WHITE,LIGHT,1.7f);ring(c,5,40,0,0,Color.WHITE,LIGHT,2f);puff(Particle.FIREWORK,c.clone().add(0,1,0),18,1,1,1,.08);puff(Particle.ENCHANT,c,20,1,1,1,.04);puff(Particle.TOTEM_OF_UNDYING,c,30,1,1,1,.08);sound(c,Sound.ITEM_TOTEM_USE,1,1.2f);}
}
