package com.anomaly;

import org.bukkit.*;
import net.kyori.adventure.text.Component;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

public final class AnomalyPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private final Map<UUID, PlayerData> data = new HashMap<>();
    private final Map<UUID, Set<UUID>> trusts = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> requests = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<UUID> abilityDamageCasters = new HashSet<>();
    private final Set<UUID> shieldProcessing = new HashSet<>();
    private final Map<UUID, Long> airDoubleJumpCooldowns = new HashMap<>();
    private final Map<UUID, Long> abilityDebounceNanos = new HashMap<>();
    private final Map<UUID, Integer> anomalyDeathSlots = new HashMap<>();
    private final Map<UUID, Integer> anomalyCursorOrigins = new HashMap<>();
    private final Map<UUID, Set<org.bukkit.scheduler.BukkitTask>> playerAbilityTasks = new HashMap<>();
    private final Set<UUID> rollingPlayers = new HashSet<>();
    private final Map<UUID,Integer> rimebrandStacks = new HashMap<>();
    private final Map<UUID,UUID> rimebrandCasters = new HashMap<>();
    private final Map<UUID,Long> stoneguardUntil = new HashMap<>();
    private final Map<UUID,Double> reversalStored = new HashMap<>();
    private final Map<UUID,Long> luckyDodgeReadyAt = new HashMap<>(), lightProtectionReadyAt = new HashMap<>(), secondDawnReadyAt = new HashMap<>(), earthArmorReadyAt = new HashMap<>();
    private final Map<UUID,ArmorTransform> earthArmorTransforms = new HashMap<>();
    private record ArmorTransform(org.bukkit.inventory.ItemStack[] original, long expiresAt, int transformedPieces) {}
    private final Map<String, BlockState> voidDomainOriginalBlocks = new LinkedHashMap<>();
    private final Set<String> voidDomainProtectedBlocks = new HashSet<>();
    private org.bukkit.scheduler.BukkitTask voidDomainTask;
    private boolean voidDomainActive = false;
    private boolean voidDomainSealed = false;
    private UUID voidDomainCasterId;
    private org.bukkit.scheduler.BukkitTask voidDomainBuildTask;
    private World voidDomainWorld;
    private int voidDomainMinX, voidDomainMaxX, voidDomainMinY, voidDomainMaxY, voidDomainMinZ, voidDomainMaxZ;
    private Location voidDomainCenter;
    private int voidDomainRadius;
    private final Map<UUID, org.bukkit.scheduler.BukkitTask> rollTasks = new HashMap<>();
    private final Fx fx = new Fx(this);
    private final ExecutorService storageExecutor = Executors.newSingleThreadExecutor(task -> { Thread thread = new Thread(task, "AnomalySMP-Storage"); thread.setDaemon(true); return thread; });
    private File dataFile;
    private File trustFile;
    private File traderFile;
    private File voidDomainFile;
    private Location traderLocation;
    private UUID traderUuid;
    private boolean traderShouldSpawn = false;
    private final String traderTitle = ChatColor.DARK_PURPLE + "Anomaly Trader";
    private NamespacedKey itemKey;
    private NamespacedKey traderKey;
    private NamespacedKey stage2RecipeKey;
    private NamespacedKey stage3RecipeKey;

    private record DomainRecoveryBlock(World world, int x, int y, int z, org.bukkit.block.data.BlockData data) {}

    private static final class TraderHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    private static final class PlayerData {
        String anomaly = "";
        int stage = 1, kills = 0, deaths = 0;
        final Map<String, Long> abilityCooldowns = new HashMap<>();
        long lastRequest = 0L;
        long shieldReadyAt = 0L;
        int voltageHitStacks = 0;
        boolean pendingReroll = false;
        int lightningShotsUsed = 0;
        long maceCooldownUntil = 0L;
        long abilityLockoutUntil = 0L;
        final Map<Integer, String> abilitySlots = new HashMap<>();
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        itemKey = new NamespacedKey(this, "anomaly_item");
        traderKey = new NamespacedKey(this, "anomaly_trader");
        stage2RecipeKey = new NamespacedKey(this, "stage_2_upgrader_recipe");
        stage3RecipeKey = new NamespacedKey(this, "stage_3_upgrader_recipe");
        dataFile = new File(getDataFolder(), "players.yml");
        trustFile = new File(getDataFolder(), "trust.yml");
        traderFile = new File(getDataFolder(), "trader.yml");
        voidDomainFile = new File(getDataFolder(), "void-domain-recovery.yml");
        restorePersistedVoidDomain();
        loadData();
        loadTrusts();
        var anomalyCommand=getCommand("anomaly");
        if(anomalyCommand==null){getLogger().severe("plugin.yml does not declare the /anomaly command; disabling.");getServer().getPluginManager().disablePlugin(this);return;}
        anomalyCommand.setExecutor(this);
        anomalyCommand.setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
        registerRecipes();
        long saveIntervalSeconds = Math.max(1L, Math.min(86_400L,
                getConfig().getLong("settings.save-interval-seconds", 60L)));
        long saveInterval = saveIntervalSeconds * 20L;
        getServer().getScheduler().runTaskTimer(this, this::saveAll, saveInterval, saveInterval);
        getServer().getScheduler().runTaskTimer(this, this::tickPassives, 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, this::tickAbilityCooldownHud, 1L, 5L);
        loadTraderState();
        getServer().getScheduler().runTaskLater(this, this::restoreTrader, 1L);
        getServer().getScheduler().runTaskLater(this, () -> Bukkit.getOnlinePlayers().forEach(p -> { restoreMaceCooldown(p); updateVoidAttributes(p); if (profile(p.getUniqueId()).anomaly.isBlank() && !profile(p.getUniqueId()).pendingReroll) startRollAnimation(p); }), 1L);
        getServer().getScheduler().runTaskTimer(this, this::tickTraderEffects, 10L, 10L);
        getLogger().info("AnomalySMP enabled.");
    }

    @Override public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) restoreNetherforgedArmor(player);
        restoreVoidDomain();
        for (UUID id : new ArrayList<>(playerAbilityTasks.keySet())) cancelPlayerAbilityTasks(id);
        Bukkit.getScheduler().cancelTasks(this);
        saveAll(); saveTrusts(); saveTraderState(traderShouldSpawn);
        storageExecutor.shutdown();
        try { if (!storageExecutor.awaitTermination(5, TimeUnit.SECONDS)) storageExecutor.shutdownNow(); }
        catch (InterruptedException ex) { storageExecutor.shutdownNow(); Thread.currentThread().interrupt(); }
    }

    private void spawnParticle(Particle particle, Location location, int count, double offsetX, double offsetY, double offsetZ, double extra) {
        if (location == null || location.getWorld() == null || !getConfig().getBoolean("settings.effects.particles-enabled", true)) return;
        double density=getConfig().getDouble("settings.effects.particle-density",1.0);
        if(!Double.isFinite(density)) density=1.0;
        int scaled=count<=0?0:(density<=0?0:Math.min(40,Math.max(1,(int)Math.round(count*Math.max(0,Math.min(1.0,density))))));
        if(scaled>0) location.getWorld().spawnParticle(particle, location, scaled, offsetX, offsetY, offsetZ, extra);
    }
    private void spawnParticle(Particle particle, Location location, int count) { spawnParticle(particle, location, count, 0, 0, 0, 0); }
    private void playSound(Location location, Sound sound, float volume, float pitch) {
        if (location == null || location.getWorld() == null || !getConfig().getBoolean("settings.effects.sounds-enabled", true)) return;
        location.getWorld().playSound(location, sound, volume, pitch);
    }
    private PlayerData profile(UUID id) { return data.computeIfAbsent(id, k -> new PlayerData()); }

    private boolean debounceAbility(Player player) {
        long now = System.nanoTime();
        long previous = abilityDebounceNanos.getOrDefault(player.getUniqueId(), 0L);
        if (now - previous < 100_000_000L) return true;
        abilityDebounceNanos.put(player.getUniqueId(), now);
        return false;
    }

    org.bukkit.scheduler.BukkitTask trackPlayerAbilityTask(Player owner, org.bukkit.scheduler.BukkitTask task) {
        playerAbilityTasks.computeIfAbsent(owner.getUniqueId(), ignored -> new HashSet<>()).add(task);
        return task;
    }

    private void restoreAnomalyCursor(Player player) {
        org.bukkit.inventory.ItemStack cursor = player.getItemOnCursor();
        UUID id = player.getUniqueId();
        if (!isAnomalyItem(cursor)) {
            anomalyCursorOrigins.remove(id);
            return;
        }
        int slot = anomalyCursorOrigins.getOrDefault(id, player.getInventory().getHeldItemSlot());
        if (slot == 40) {
            org.bukkit.inventory.ItemStack displaced = player.getInventory().getItemInOffHand();
            if (isAnomalyItem(displaced)) {
                player.setItemOnCursor(null);
                anomalyCursorOrigins.remove(id);
                return;
            }
            if (displaced != null && !displaced.getType().isAir()) {
                Map<Integer, org.bukkit.inventory.ItemStack> leftovers = player.getInventory().addItem(displaced);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }
            player.getInventory().setItemInOffHand(cursor);
        } else {
            int destination = slot >= 0 && slot < 36 ? slot : player.getInventory().getHeldItemSlot();
            org.bukkit.inventory.ItemStack displaced = player.getInventory().getItem(destination);
            if (isAnomalyItem(displaced)) {
                player.setItemOnCursor(null);
                anomalyCursorOrigins.remove(id);
                return;
            }
            if (displaced != null && !displaced.getType().isAir()) {
                Map<Integer, org.bukkit.inventory.ItemStack> leftovers = player.getInventory().addItem(displaced);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }
            player.getInventory().setItem(destination, cursor);
        }
        player.setItemOnCursor(null);
        anomalyCursorOrigins.remove(id);
    }

    private void cancelPlayerAbilityTasks(UUID id) {
        Set<org.bukkit.scheduler.BukkitTask> tasks = playerAbilityTasks.remove(id);
        if (tasks != null) for (org.bukkit.scheduler.BukkitTask task : tasks) task.cancel();
    }

    private void prunePlayerAbilityTasks() {
        playerAbilityTasks.entrySet().removeIf(entry -> {
            entry.getValue().removeIf(task -> task.isCancelled()
                    || (!Bukkit.getScheduler().isQueued(task.getTaskId()) && !Bukkit.getScheduler().isCurrentlyRunning(task.getTaskId())));
            return entry.getValue().isEmpty();
        });
    }
    private int requiredStage(String ability) {
        return switch (ability) {
            case "void-collapse", "lightning-strike", "flame-burst", "rimebrand", "stoneguard", "seed-of-ruin", "revelation", "loaded-shot" -> 1;
            case "magma-eruption", "crystal-arsenal", "faultline", "verdant-sanctuary", "radiant-sanctuary", "fates-gamble" -> 2;
            case "meteor-crash", "glacial-cataclysm", "titans-grasp", "apex-bloom", "divine-reversal", "jackpot" -> 3;
            case "void-step", "lightning-strike-plus", "flash-dash" -> 2;
            case "void-domain", "thunderstorm", "thunder-dash", "godstrike" -> 3;
            case "air-dash" -> 1;
            case "gale-burst" -> 2;
            case "tempest-slam" -> 3;
            default -> 99;
        };
    }
    private void tickAbilityCooldownHud() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerData d = profile(p.getUniqueId());
            if (d.anomaly.isBlank() || rollingPlayers.contains(p.getUniqueId())) continue;
            String left = abilityForInput(d, "left");
            String right = abilityForInput(d, "right");
            String third = abilityForInput(d, "offhand");
            List<String> parts = new ArrayList<>();
            if (left != null) parts.add(hudCooldown(d, left, now));
            if (right != null) parts.add(hudCooldown(d, right, now));
            if (third != null) parts.add(hudCooldown(d, third, now));
            if (!parts.isEmpty()) {
                String message = String.join(" &8| ", parts);
                p.sendActionBar(Component.text(ChatColor.translateAlternateColorCodes('&', message)));
            }
        }
    }

    private String hudCooldown(PlayerData d, String ability, long now) {
        long remaining = d.abilityCooldowns.getOrDefault(ability, 0L) - now;
        if (remaining <= 0L) return "&aREADY";
        return "&c" + ((remaining + 999L) / 1000L) + "s";
    }
    private void tickPassives() {
        prunePlayerAbilityTasks();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerData d = profile(p.getUniqueId());
            if (d.anomaly.equals("FROST")) p.setFreezeTicks(0);
            if (d.anomaly.equals("LIGHT") && p.hasPotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS)) p.removePotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
            if (d.anomaly.equals("NATURE") && p.getHealth() < p.getMaxHealth())
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.REGENERATION, 45, 0, true, false, false));
            if (d.anomaly.equals("AIR") && p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
                long readyAt = airDoubleJumpCooldowns.getOrDefault(p.getUniqueId(), 0L);
                if (p.isOnGround() || System.currentTimeMillis() >= readyAt) {
                    if (!p.isFlying()) p.setAllowFlight(true);
                } else if (!p.isFlying()) p.setAllowFlight(false);
            }
            if (d.anomaly.equals("EARTH")) tryActivateNetherforgedArmor(p);
            if (d.anomaly.equals("LIGHT") && d.stage >= 2 && p.getHealth() <= 10.0
                    && System.currentTimeMillis() >= lightProtectionReadyAt.getOrDefault(p.getUniqueId(), 0L)) {
                lightProtectionReadyAt.put(p.getUniqueId(), System.currentTimeMillis() + 60_000L);
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE, 80, 1, true, false, false));
                spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 28, .6, .8, .6, .08);
                playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, .7f, 1.5f);
            }
            if (d.anomaly.equals("VOLTAGE") && d.stage >= 1 && d.voltageHitStacks > 0)
                fx.voltageAura(p.getLocation().add(0, 1, 0), d.voltageHitStacks);
        }
    }
    private void spawnDust(Location at,int count,double x,double y,double z,Color color,float size) {
        if(at==null||at.getWorld()==null||!getConfig().getBoolean("settings.effects.particles-enabled",true))return;
        double density=Math.max(0,Math.min(1,getConfig().getDouble("settings.effects.particle-density",1)));
        int scaled=count<=0?0:Math.max(1,(int)Math.round(count*density));
        if(scaled>0)at.getWorld().spawnParticle(Particle.DUST,at,scaled,x,y,z,0,new Particle.DustOptions(color,size));
    }

    private Material netheriteForDiamond(Material type) {
        return switch (type) {
            case DIAMOND_BOOTS -> Material.NETHERITE_BOOTS;
            case DIAMOND_LEGGINGS -> Material.NETHERITE_LEGGINGS;
            case DIAMOND_CHESTPLATE -> Material.NETHERITE_CHESTPLATE;
            case DIAMOND_HELMET -> Material.NETHERITE_HELMET;
            default -> null;
        };
    }

    private Material diamondForNetherite(Material type) {
        return switch (type) {
            case NETHERITE_BOOTS -> Material.DIAMOND_BOOTS;
            case NETHERITE_LEGGINGS -> Material.DIAMOND_LEGGINGS;
            case NETHERITE_CHESTPLATE -> Material.DIAMOND_CHESTPLATE;
            case NETHERITE_HELMET -> Material.DIAMOND_HELMET;
            default -> null;
        };
    }

    private org.bukkit.inventory.ItemStack convertArmorPiece(org.bukkit.inventory.ItemStack source, Material targetType) {
        if (source == null || targetType == null) return source == null ? null : source.clone();
        org.bukkit.inventory.ItemStack converted = source.clone();
        org.bukkit.inventory.meta.ItemMeta originalMeta = source.getItemMeta();
        converted.setType(targetType);
        if (originalMeta != null) converted.setItemMeta(originalMeta);
        org.bukkit.inventory.meta.ItemMeta convertedMeta = converted.getItemMeta();
        if (convertedMeta instanceof org.bukkit.inventory.meta.Damageable damageable) {
            int maxDurability = targetType.getMaxDurability();
            if (maxDurability > 0 && damageable.getDamage() >= maxDurability) {
                damageable.setDamage(maxDurability - 1);
                converted.setItemMeta(convertedMeta);
            }
        }
        return converted;
    }

    private void removeNetherforgedModifiers(Player player) {
        var toughness = player.getAttribute(Attribute.ARMOR_TOUGHNESS);
        if (toughness != null) toughness.getModifiers().stream()
                .filter(m -> m.getKey().equals(new NamespacedKey(this, "netherforged_toughness_offset")))
                .toList().forEach(toughness::removeModifier);
        var knockback = player.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (knockback != null) knockback.getModifiers().stream()
                .filter(m -> m.getKey().equals(new NamespacedKey(this, "netherforged_knockback_offset")))
                .toList().forEach(knockback::removeModifier);
    }

    private void tryActivateNetherforgedArmor(Player player) {
        UUID id = player.getUniqueId();
        if (!player.isOnline() || player.isDead() || !profile(id).anomaly.equals("EARTH")
                || player.getHealth() > 4.0 || earthArmorTransforms.containsKey(id)
                || System.currentTimeMillis() < earthArmorReadyAt.getOrDefault(id, 0L)) return;
        activateNetherforgedArmor(player);
    }
    private void activateNetherforgedArmor(Player player) {
        UUID id = player.getUniqueId();
        org.bukkit.inventory.ItemStack[] current = player.getInventory().getArmorContents();
        org.bukkit.inventory.ItemStack[] original = new org.bukkit.inventory.ItemStack[current.length];
        org.bukkit.inventory.ItemStack[] transformed = new org.bukkit.inventory.ItemStack[current.length];
        boolean changed = false;
        int transformedPieces = 0;
        for (int i = 0; i < current.length; i++) {
            original[i] = current[i] == null ? null : current[i].clone();
            transformed[i] = current[i] == null ? null : current[i].clone();
            if (transformed[i] == null) continue;
            Material netherite = netheriteForDiamond(transformed[i].getType());
            if (netherite != null) {
                transformed[i] = convertArmorPiece(transformed[i], netherite);
                changed = true;
                transformedPieces++;
            }
        }
        if (!changed) return;
        removeNetherforgedModifiers(player);
        player.getInventory().setArmorContents(transformed);
        earthArmorTransforms.put(id, new ArmorTransform(original, System.currentTimeMillis() + 60_000L, transformedPieces));
        earthArmorReadyAt.put(id, System.currentTimeMillis() + 120_000L);
        spawnDust(player.getLocation().add(0, 1, 0), 65, .8, 1, .8, Color.fromRGB(190, 75, 35), 1.7f);
        spawnParticle(Particle.LAVA, player.getLocation().add(0, 1, 0), 22, .6, .8, .6, .02);
        playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1, .8f);
        tell(player, "&6Netherforged Armor activated for 60 seconds!");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) restoreNetherforgedArmor(player);
        }, 1200L);
    }
    private void restoreNetherforgedArmor(Player player) {
        ArmorTransform transform = earthArmorTransforms.remove(player.getUniqueId());
        if (transform == null) return;
        removeNetherforgedModifiers(player);
        org.bukkit.inventory.ItemStack[] current = player.getInventory().getArmorContents();
        org.bukkit.inventory.ItemStack[] original = transform.original();
        for (int i = 0; i < Math.min(current.length, original.length); i++) {
            if (original[i] == null) continue;
            Material transformedType = netheriteForDiamond(original[i].getType());
            if (transformedType == null) continue;
            if (current[i] != null && current[i].getType() == transformedType)
                current[i] = convertArmorPiece(current[i], original[i].getType());
            else if (current[i] == null)
                current[i] = original[i].clone();
        }
        player.getInventory().setArmorContents(current);
        if (player.isOnline()) {
            spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 24, .5, .7, .5, .03);
            playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, .8f, 1);
            tell(player, "&7Netherforged Armor faded.");
        }
    }

    private void updateVoidAttributes(Player p) {
        var speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        var resistance = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (speed == null || resistance == null) return;
        NamespacedKey oldVoidSpeedKey = new NamespacedKey(this, "void_speed");
        NamespacedKey resistKey = new NamespacedKey(this, "void_knockback_resistance");
        speed.getModifiers().stream().filter(m -> oldVoidSpeedKey.equals(m.getKey())).toList().forEach(speed::removeModifier);
        resistance.getModifiers().stream().filter(m -> resistKey.equals(m.getKey())).toList().forEach(resistance::removeModifier);
        PlayerData d = profile(p.getUniqueId());
        if (d.anomaly.equals("VOID") && d.stage >= 1) {
            double knockback = Math.max(0, Math.min(1, getConfig().getDouble("settings.void.knockback-resistance", .15)));
            if (knockback > 0) resistance.addModifier(new AttributeModifier(resistKey, knockback, AttributeModifier.Operation.ADD_NUMBER));
        }
        NamespacedKey airResistanceKey = new NamespacedKey(this, "air_knockback_resistance");
        resistance.getModifiers().stream().filter(m -> airResistanceKey.equals(m.getKey())).toList().forEach(resistance::removeModifier);
        if (d.anomaly.equals("AIR") && d.stage >= 3) {
            double knockback = Math.max(0, Math.min(1, getConfig().getDouble("settings.air.stage-3-knockback-resistance", .20)));
            if (knockback > 0) resistance.addModifier(new AttributeModifier(airResistanceKey, knockback, AttributeModifier.Operation.ADD_NUMBER));
        }
        NamespacedKey earthResistanceKey = new NamespacedKey(this, "earth_knockback_resistance");
        resistance.getModifiers().stream().filter(m -> earthResistanceKey.equals(m.getKey())).toList().forEach(resistance::removeModifier);
        if (d.anomaly.equals("EARTH") && d.stage >= 1) resistance.addModifier(new AttributeModifier(earthResistanceKey, .15, AttributeModifier.Operation.ADD_NUMBER));
        NamespacedKey voltageKey = new NamespacedKey(this, "voltage_combo_speed");
        speed.getModifiers().stream().filter(m -> voltageKey.equals(m.getKey())).toList().forEach(speed::removeModifier);
        if (d.anomaly.equals("VOLTAGE") && d.stage >= 1 && d.voltageHitStacks > 0) {
            double perStack = Math.max(0, getConfig().getDouble("settings.voltage.combo-speed-per-hit", .02));
            int maxStacks = Math.max(1, getConfig().getInt("settings.voltage.combo-speed-max-stacks", 5));
            double bonus = Math.min(.10, perStack * Math.min(d.voltageHitStacks, maxStacks));
            if (bonus > 0) speed.addModifier(new AttributeModifier(voltageKey, bonus, AttributeModifier.Operation.ADD_NUMBER));
        }
    }
    private String msg(String s) { return ChatColor.translateAlternateColorCodes('&', getConfig().getString("messages.prefix", "&5&lANOMALY &8» ") + s); }
    private void tell(CommandSender sender, String s) { sender.sendMessage(msg(s)); }
    private boolean admin(CommandSender s) { if (s.hasPermission("anomaly.admin")) return true; tell(s, "&cYou do not have permission."); return false; }
    private boolean canUse(CommandSender s) { if (s.hasPermission("anomaly.use")) return true; tell(s, "&cYou do not have permission to use Anomaly features."); return false; }
    private Player online(String name) { return Bukkit.getPlayerExact(name); }
    private void assign(Player p, String type) {
        UUID id = p.getUniqueId();
        if (id.equals(voidDomainCasterId)) restoreVoidDomain();
        restoreNetherforgedArmor(p);
        cancelPlayerAbilityTasks(id);
        PlayerData d = profile(id);
        org.bukkit.scheduler.BukkitTask activeRoll = rollTasks.remove(id);
        if (activeRoll != null) activeRoll.cancel();
        rollingPlayers.remove(id);
        d.anomaly = type.toUpperCase(Locale.ROOT); d.stage = 1; d.kills = 0; d.deaths = 0;
        d.abilityCooldowns.clear(); d.abilitySlots.clear(); d.voltageHitStacks = 0; d.lightningShotsUsed = 0; d.pendingReroll = false;
        luckyDodgeReadyAt.remove(id); lightProtectionReadyAt.remove(id); secondDawnReadyAt.remove(id); earthArmorReadyAt.remove(id);
        updateVoidAttributes(p);
        refreshAirFlight(p);
        giveAnomalyItem(p, d.anomaly);
        p.sendMessage(msg(getConfig().getString("messages.assigned", "&dYour Anomaly is &f%anomaly%&d.").replace("%anomaly%", d.anomaly)));
        fx.assigned(p, d.anomaly);
        saveAll();
    }

    private String anomalyItemKind(String anomaly) { return "ANOMALY_" + anomaly.toUpperCase(Locale.ROOT); }

    private boolean hasAnomalyInPlayerInventory(Player player) {
        return isAnomalyItem(player.getInventory().getItemInOffHand())
                || Arrays.stream(player.getInventory().getStorageContents()).anyMatch(this::isAnomalyItem)
                || Arrays.stream(player.getInventory().getArmorContents()).anyMatch(this::isAnomalyItem);
    }

    private boolean isAnomalyItem(org.bukkit.inventory.ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        String kind = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return kind != null && Set.of("ANOMALY_VOID", "ANOMALY_VOLTAGE", "ANOMALY_AIR", "ANOMALY_PYRO", "ANOMALY_FROST", "ANOMALY_EARTH", "ANOMALY_NATURE", "ANOMALY_LIGHT", "ANOMALY_LUCK").contains(kind);
    }

    private boolean isHoldingMatchingAnomaly(Player player, EquipmentSlot hand) {
        PlayerData d = profile(player.getUniqueId());
        if (d.anomaly.isBlank()) return false;
        org.bukkit.inventory.ItemStack held = hand == EquipmentSlot.OFF_HAND
                ? player.getInventory().getItemInOffHand() : player.getInventory().getItemInMainHand();
        return isAnomalyItem(held) && anomalyItemKind(d.anomaly).equals(
                held.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING));
    }
    private boolean isHoldingMatchingAnomaly(Player player) {
        return isHoldingMatchingAnomaly(player, EquipmentSlot.HAND);
    }

    private void giveAnomalyItem(Player player, String anomaly) {
        if (isAnomalyItem(player.getItemOnCursor())) player.setItemOnCursor(null);
        anomalyCursorOrigins.remove(player.getUniqueId());
        for(int i=0;i<player.getInventory().getSize();i++) if(isAnomalyItem(player.getInventory().getItem(i))) player.getInventory().setItem(i,null);
        org.bukkit.inventory.ItemStack[] armor=player.getInventory().getArmorContents();
        for(int i=0;i<armor.length;i++) if(isAnomalyItem(armor[i])) armor[i]=null;
        player.getInventory().setArmorContents(armor);
        if(isAnomalyItem(player.getInventory().getItemInOffHand())) player.getInventory().setItemInOffHand(null);
        org.bukkit.inventory.ItemStack anomalyItem=customItem(anomalyItemKind(anomaly));
        Map<Integer, org.bukkit.inventory.ItemStack> leftovers = player.getInventory().addItem(anomalyItem);
        if (!leftovers.isEmpty()) {
            int slot=player.getInventory().getHeldItemSlot();
            org.bukkit.inventory.ItemStack displaced=player.getInventory().getItem(slot);
            if(displaced!=null&&!displaced.getType().isAir()) {
                Map<Integer,org.bukkit.inventory.ItemStack> remaining=player.getInventory().addItem(displaced);
                remaining.values().forEach(extra->player.getWorld().dropItemNaturally(player.getLocation(),extra));
            }
            player.getInventory().setItem(slot,anomalyItem);
            tell(player, "&eYour inventory was full, so your Anomaly item was placed in your selected hotbar slot.");
        }
    }

    private String randomAnomaly(String avoid) {
        List<String> available = getConfig().getStringList("settings.available-anomalies");
        if (available.isEmpty()) available = List.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK");
        List<String> choices = available.stream().map(v -> v.toUpperCase(Locale.ROOT)).filter(v -> Set.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK").contains(v)).distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (choices.isEmpty()) choices = new ArrayList<>(List.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK"));
        if (choices.size() > 1) choices.removeIf(a -> a.equalsIgnoreCase(avoid));
        return choices.get(new Random().nextInt(choices.size()));
    }
    private void startRollAnimation(Player player) {
        UUID id = player.getUniqueId();
        if (!rollingPlayers.add(id)) { tell(player, "&cAn Anomaly roll is already running."); return; }
        List<String> choices = getConfig().getStringList("settings.available-anomalies");
        if (choices.isEmpty()) choices = List.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK");
        List<String> display = choices.stream()
                .map(v -> v.toUpperCase(Locale.ROOT))
                .filter(v -> Set.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK").contains(v))
                .distinct()
                .toList();
        if (display.isEmpty()) display = List.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK");
        final List<String> rollOptions = display;
        org.bukkit.scheduler.BukkitTask task = new org.bukkit.scheduler.BukkitRunnable() {
            int frame = 0;
            @Override public void run() {
                if (!player.isOnline()) { rollingPlayers.remove(id); rollTasks.remove(id); cancel(); return; }
                if (frame >= 8) {
                    rollingPlayers.remove(id); rollTasks.remove(id);
                    assign(player, randomAnomaly(profile(id).anomaly));
                    player.sendTitle(ChatColor.DARK_PURPLE + "ANOMALY", ChatColor.LIGHT_PURPLE + "Your fate is sealed", 2, 35, 10);
                    cancel(); return;
                }
                String shown = rollOptions.get(frame % rollOptions.size()).toUpperCase(Locale.ROOT);
                player.sendTitle(ChatColor.DARK_PURPLE + "ANOMALY", ChatColor.LIGHT_PURPLE + shown, 0, 6, 0);
                fx.rollTick(player, shown, frame);
                frame++;
            }
        }.runTaskTimer(this, 0L, 5L);
        rollTasks.put(id, task);
    }
    private void beginReroll(Player player) {
        PlayerData d = profile(player.getUniqueId());
        if (d.pendingReroll || rollingPlayers.contains(player.getUniqueId())) { tell(player, "&cA reroll is already in progress."); return; }
        if (d.anomaly.isBlank()) { tell(player, "&cYou do not have an Anomaly."); return; }
        d.pendingReroll = true; saveAll();
        rollingPlayers.add(player.getUniqueId());
        player.sendTitle(ChatColor.DARK_PURPLE + "REROLLING", ChatColor.LIGHT_PURPLE + "The Void is reshaping your fate...", 2, 30, 5);
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.LEVITATION, 85, 0, true, false, false));
        fx.rerollStart(player);
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                if (!player.isOnline() || ticks++ >= 40) { cancel(); return; }
                Location center = player.getLocation();
                double rotation = ticks * 0.22;
                String[] orbitAnomalies = {"VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK"};
                for (int anomalyIndex = 0; anomalyIndex < orbitAnomalies.length; anomalyIndex++) {
                    String anomaly = orbitAnomalies[anomalyIndex];
                    double phase = rotation + anomalyIndex * (Math.PI * 2.0 / orbitAnomalies.length);
                    double orbitRadius = 1.05 + anomalyIndex * 0.10;
                    double orbitHeight = 0.45 + anomalyIndex * 0.48;
                    for (int point = 0; point < 8; point++) {
                        double angle = phase + (Math.PI * 2.0 * point / 8.0);
                        Location particle = center.clone().add(Math.cos(angle) * orbitRadius,
                                orbitHeight + Math.sin(angle * 2.0 + ticks * 0.12) * 0.10,
                                Math.sin(angle) * orbitRadius);
                        fx.rerollOrbitPoint(particle, anomaly, point);
                    }
                }
            }
        }.runTaskTimer(this, 0L, 2L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) finishReroll(player);
        }, 80L);
    }
    private void finishReroll(Player player) {
        PlayerData d = profile(player.getUniqueId());
        if (!d.pendingReroll) return;
        player.removePotionEffect(org.bukkit.potion.PotionEffectType.LEVITATION);
        String next = randomAnomaly(d.anomaly);
        assign(player, next);
        player.sendTitle(ChatColor.DARK_PURPLE + "ANOMALY", ChatColor.LIGHT_PURPLE + next, 2, 45, 10);
        fx.rerollFinish(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRerollDamage(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && rollingPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRerollMove(PlayerMoveEvent event) {
        if (!rollingPlayers.contains(event.getPlayer().getUniqueId()) || event.getTo() == null) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location locked = from.clone();
            locked.setYaw(to.getYaw());
            locked.setPitch(to.getPitch());
            event.setTo(locked);
        }
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        PlayerData d = profile(e.getPlayer().getUniqueId());
        restoreMaceCooldown(e.getPlayer());
        updateVoidAttributes(e.getPlayer());
        refreshAirFlight(e.getPlayer());
        if (!d.anomaly.isBlank()) {
            String expectedKind = anomalyItemKind(d.anomaly);
            org.bukkit.inventory.ItemStack offhand = e.getPlayer().getInventory().getItemInOffHand();
            boolean hasCorrectOffhand = isAnomalyItem(offhand)
                    && expectedKind.equals(offhand.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING));
            boolean hasCorrectStorageItem = Arrays.stream(e.getPlayer().getInventory().getStorageContents()).anyMatch(item ->
                    isAnomalyItem(item)
                            && expectedKind.equals(item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING)));
            if (!hasCorrectOffhand && !hasCorrectStorageItem) giveAnomalyItem(e.getPlayer(), d.anomaly);
        }
        if (d.pendingReroll) finishReroll(e.getPlayer());
        if (d.anomaly.isBlank() && !d.pendingReroll) startRollAnimation(e.getPlayer());
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) {
        Player player=e.getPlayer(); UUID id=player.getUniqueId();
        restoreAnomalyCursor(player);
        restoreNetherforgedArmor(player);
        airDoubleJumpCooldowns.remove(id); abilityDebounceNanos.remove(id); anomalyDeathSlots.remove(id); anomalyCursorOrigins.remove(id);
        stoneguardUntil.remove(id); reversalStored.remove(id);
        rimebrandStacks.remove(id);
        rimebrandCasters.remove(id);
        rimebrandCasters.entrySet().removeIf(entry -> entry.getValue().equals(id));
        rimebrandStacks.keySet().removeIf(victim -> !rimebrandCasters.containsKey(victim));
        if (id.equals(voidDomainCasterId)) restoreVoidDomain();
        cancelPlayerAbilityTasks(id);
        if(player.getGameMode()!=GameMode.CREATIVE&&player.getGameMode()!=GameMode.SPECTATOR){player.setFlying(false);player.setAllowFlight(false);}
        if(profile(id).pendingReroll) finishReroll(player);
        org.bukkit.scheduler.BukkitTask task=rollTasks.remove(id);if(task!=null)task.cancel();
        rollingPlayers.remove(id); saveAll();
    }

    @EventHandler public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        Player player=event.getPlayer(); UUID id=player.getUniqueId();
        if (id.equals(voidDomainCasterId)) restoreVoidDomain();
        cancelPlayerAbilityTasks(id); airDoubleJumpCooldowns.remove(id);
        if(player.getGameMode()!=GameMode.CREATIVE&&player.getGameMode()!=GameMode.SPECTATOR){player.setFlying(false);player.setAllowFlight(false);}
        Bukkit.getScheduler().runTask(this,()->refreshAirFlight(player));
    }

    @EventHandler public void onGameModeChange(org.bukkit.event.player.PlayerGameModeChangeEvent event) {
        Player player=event.getPlayer();
        if (player.getUniqueId().equals(voidDomainCasterId)) restoreVoidDomain();
        cancelPlayerAbilityTasks(player.getUniqueId());
        if(event.getNewGameMode()==GameMode.CREATIVE||event.getNewGameMode()==GameMode.SPECTATOR){
            player.setFlying(false); player.setAllowFlight(false); airDoubleJumpCooldowns.remove(player.getUniqueId());
        }
        Bukkit.getScheduler().runTask(this,()->refreshAirFlight(player));
    }

    @EventHandler public void onAnomalyDrop(PlayerDropItemEvent e) {
        if (isAnomalyItem(e.getItemDrop().getItemStack())) { e.setCancelled(true); tell(e.getPlayer(), "&cYour Anomaly cannot be dropped."); }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        boolean current = isAnomalyItem(event.getCurrentItem());
        boolean cursor = isAnomalyItem(event.getCursor());
        boolean hotbar = event.getHotbarButton() >= 0
                && isAnomalyItem(player.getInventory().getItem(event.getHotbarButton()));
        boolean collectCouldMoveAnomaly = event.getAction() == org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR
                && hasAnomalyInPlayerInventory(player);
        if (!current && !cursor && !hotbar && !collectCouldMoveAnomaly) return;

        // An Anomaly may move freely between the player's 36 storage/hotbar slots
        // and offhand. It must never be shift-clicked or transferred into another inventory.
        if (event.getClickedInventory() != player.getInventory()
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ALL_CURSOR
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ONE_CURSOR
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ALL_SLOT
                || event.getAction() == org.bukkit.event.inventory.InventoryAction.DROP_ONE_SLOT) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyInventoryDrag(InventoryDragEvent event) {
        boolean carriesAnomaly = isAnomalyItem(event.getOldCursor());
        boolean touchesAnomaly = event.getRawSlots().stream()
                .anyMatch(raw -> isAnomalyItem(event.getView().getItem(raw)));
        if (!carriesAnomaly && !touchesAnomaly) return;

        int topSize = event.getView().getTopInventory().getSize();
        boolean onlyPlayerStorage = event.getRawSlots().stream().allMatch(raw -> {
            if (raw < topSize) return false;
            int playerSlot = raw - topSize;
            return (playerSlot >= 0 && playerSlot < 36) || playerSlot == 40;
        });
        if (!onlyPlayerStorage) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyHandSwap(PlayerSwapHandItemsEvent event) {
        // F-key swaps between main hand and offhand are allowed in either direction.
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnomalyArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent event) {
        if (isAnomalyItem(event.getPlayerItem()) || isAnomalyItem(event.getArmorStandItem()))
            event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyItemFrame(PlayerItemFrameChangeEvent event) {
        if(isAnomalyItem(event.getItemStack())||isAnomalyItem(event.getItemFrame().getItem())) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyHopperMove(InventoryMoveItemEvent event) {
        if(isAnomalyItem(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyHopperPickup(InventoryPickupItemEvent event) {
        if(isAnomalyItem(event.getItem().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAnomalyDispense(BlockDispenseEvent event) {
        if(isAnomalyItem(event.getItem())) event.setCancelled(true);
    }
    @EventHandler public void onAnomalyDeathDrop(PlayerDeathEvent e) {
        Player player=e.getEntity();
        UUID id=player.getUniqueId();
        int slot=-1;
        if(isAnomalyItem(player.getInventory().getItemInOffHand())) slot=40;
        else for(int i=0;i<36;i++) if(isAnomalyItem(player.getInventory().getItem(i))){slot=i;break;}
        if (isAnomalyItem(player.getItemOnCursor())) {
            if (slot < 0) slot = anomalyCursorOrigins.getOrDefault(id, player.getInventory().getHeldItemSlot());
            player.setItemOnCursor(null);
        }
        if(slot>=0) anomalyDeathSlots.put(id,slot);
        anomalyCursorOrigins.remove(id);
        e.getDrops().removeIf(this::isAnomalyItem);
    }
    @EventHandler public void onAnomalyRespawn(PlayerRespawnEvent e) {
        Player p=e.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> {
            String anomaly=profile(p.getUniqueId()).anomaly;
            if(anomaly.isBlank()) { anomalyDeathSlots.remove(p.getUniqueId()); return; }
            int slot=anomalyDeathSlots.getOrDefault(p.getUniqueId(),-1);
            for(int i=0;i<36;i++) if(isAnomalyItem(p.getInventory().getItem(i))) p.getInventory().setItem(i,null);
            if(isAnomalyItem(p.getInventory().getItemInOffHand())) p.getInventory().setItemInOffHand(null);
            org.bukkit.inventory.ItemStack item=customItem(anomalyItemKind(anomaly));
            if(slot==40) {
                org.bukkit.inventory.ItemStack displaced=p.getInventory().getItemInOffHand();
                if(displaced!=null&&!displaced.getType().isAir()){
                    Map<Integer,org.bukkit.inventory.ItemStack> left=p.getInventory().addItem(displaced);
                    left.values().forEach(extra->p.getWorld().dropItemNaturally(p.getLocation(),extra));
                }
                p.getInventory().setItemInOffHand(item);
            } else {
                int target=slot>=0&&slot<36?slot:p.getInventory().getHeldItemSlot();
                org.bukkit.inventory.ItemStack displaced=p.getInventory().getItem(target);
                if(displaced!=null&&!displaced.getType().isAir()) {
                    Map<Integer,org.bukkit.inventory.ItemStack> left=p.getInventory().addItem(displaced);
                    left.values().forEach(extra->p.getWorld().dropItemNaturally(p.getLocation(),extra));
                }
                p.getInventory().setItem(target,item);
            }
            anomalyDeathSlots.remove(p.getUniqueId());
            restoreNetherforgedArmor(p);
            refreshAirFlight(p);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEarthArmorDeath(PlayerDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        ArmorTransform transform = earthArmorTransforms.get(id);
        if (transform == null) return;
        org.bukkit.inventory.ItemStack[] updatedOriginal = Arrays.stream(transform.original())
                .map(item -> item == null ? null : item.clone())
                .toArray(org.bukkit.inventory.ItemStack[]::new);
        org.bukkit.inventory.ItemStack[] equipped = event.getEntity().getInventory().getArmorContents();
        List<org.bukkit.inventory.ItemStack> transformedDrops = new ArrayList<>();
        for (int i = 0; i < Math.min(updatedOriginal.length, equipped.length); i++) {
            if (updatedOriginal[i] == null) continue;
            Material transformedType = netheriteForDiamond(updatedOriginal[i].getType());
            if (transformedType != null && equipped[i] != null && equipped[i].getType() == transformedType) {
                updatedOriginal[i] = convertArmorPiece(equipped[i], updatedOriginal[i].getType());
                transformedDrops.add(equipped[i].clone());
            }
        }
        earthArmorTransforms.put(id, new ArmorTransform(updatedOriginal, transform.expiresAt(), transform.transformedPieces()));
        for (org.bukkit.inventory.ItemStack transformed : transformedDrops) {
            Iterator<org.bukkit.inventory.ItemStack> drops = event.getDrops().iterator();
            while (drops.hasNext()) {
                org.bukkit.inventory.ItemStack drop = drops.next();
                if (drop.isSimilar(transformed) && drop.getAmount() == transformed.getAmount()) {
                    drops.remove();
                    break;
                }
            }
        }
    }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        UUID victimId=victim.getUniqueId();
        if (victimId.equals(voidDomainCasterId)) restoreVoidDomain();
        cancelPlayerAbilityTasks(victimId); airDoubleJumpCooldowns.remove(victimId); abilityDebounceNanos.remove(victimId);
        stoneguardUntil.remove(victimId); reversalStored.remove(victimId);
        rimebrandStacks.remove(victimId);
        rimebrandCasters.remove(victimId);
        rimebrandCasters.entrySet().removeIf(entry -> entry.getValue().equals(victimId));
        rimebrandStacks.keySet().removeIf(targetId -> !rimebrandCasters.containsKey(targetId));
        if(victim.getGameMode()!=GameMode.CREATIVE&&victim.getGameMode()!=GameMode.SPECTATOR){victim.setFlying(false);victim.setAllowFlight(false);}
        PlayerData vd = profile(victimId);
        if (!vd.anomaly.isBlank()) {
            vd.deaths++;
            int threshold = Math.max(1, getConfig().getInt("settings.deaths-to-regress", 5));
            if (vd.deaths >= threshold) {
                if (vd.stage > 1) {
                    vd.stage--; updateVoidAttributes(victim);
                    victim.sendMessage(msg(getConfig().getString("messages.stage-down", "&cYour Anomaly regressed to Stage %stage%.").replace("%stage%", String.valueOf(vd.stage))));
                    fx.stageDown(victim);
                    cancelPlayerAbilityTasks(victimId);
                }
                vd.deaths = 0;
            }
        }
        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            PlayerData kd = profile(killer.getUniqueId());
            if (!kd.anomaly.isBlank()) {
                kd.kills++; kd.deaths = Math.max(0, kd.deaths - 1);
                int s2 = getConfig().getInt("settings.kills-stage-2", 5);
                int s3 = getConfig().getInt("settings.kills-stage-3", 10);
                if (kd.kills >= s3 && kd.stage < 3) evolve(killer, 3);
                else if (kd.kills >= s2 && kd.stage < 2) evolve(killer, 2);
                if (kd.stage >= 2 && kd.anomaly.equals("VOID")) {
                    double heal = Math.min(getConfig().getDouble("settings.void.kill-heal", 8.0), Math.max(0, getConfig().getDouble("settings.void.kill-heal-cap", 8.0)));
                    killer.setHealth(Math.min(killer.getMaxHealth(), killer.getHealth() + heal));
                    fx.voidKillHeal(killer.getLocation().add(0, 1, 0));
                }
            }
        }
        saveAll();
    }

    private void evolve(Player p, int stage) {
        PlayerData d = profile(p.getUniqueId());
        int previousStage = d.stage;
        d.stage = Math.min(3, Math.max(1, stage));
        if (d.stage != previousStage) {
            d.lightningShotsUsed = 0;
            d.abilityCooldowns.remove("lightning-strike");
        }
        p.sendMessage(msg(getConfig().getString("messages.stage-up", "&aYour Anomaly evolved to Stage %stage%!").replace("%stage%", String.valueOf(d.stage))));
        updateVoidAttributes(p);
        fx.stageUp(p, d.stage);
    }

    private boolean trusted(UUID a, UUID b) { return getConfig().getBoolean("settings.trust.enabled", true) && trusts.getOrDefault(a, Set.of()).contains(b) && trusts.getOrDefault(b, Set.of()).contains(a); }

    private void refundCooldown(PlayerData data, String ability) {
        data.abilityCooldowns.remove(ability);
        saveAll();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMaceCooldownDamage(EntityDamageByEntityEvent e) {
        if (!getConfig().getBoolean("settings.pvp.mace-cooldown-enabled", true)) return;
        if (!(e.getDamager() instanceof Player attacker) || !(e.getEntity() instanceof Player)) return;
        if (attacker.getInventory().getItemInMainHand().getType() != Material.MACE) return;

        PlayerData attackerData = profile(attacker.getUniqueId());
        long now = System.currentTimeMillis();
        long remaining = attackerData.maceCooldownUntil - now;
        if (remaining > 0L) {
            e.setCancelled(true);
            return;
        }

        long cooldownSeconds = Math.max(1L, Math.min(3600L,
                getConfig().getLong("settings.pvp.mace-cooldown-seconds", 60L)));
        attackerData.maceCooldownUntil = now + cooldownSeconds * 1000L;
        attacker.setCooldown(Material.MACE, (int) Math.min(Integer.MAX_VALUE, cooldownSeconds * 20L));
        scheduleMaceReadyNotification(attacker, attackerData.maceCooldownUntil);
        saveAll();
    }

    private void restoreMaceCooldown(Player player) {
        if (!getConfig().getBoolean("settings.pvp.mace-cooldown-enabled", true)) return;
        PlayerData d = profile(player.getUniqueId());
        long remaining = d.maceCooldownUntil - System.currentTimeMillis();
        if (remaining <= 0L) {
            if (d.maceCooldownUntil > 0L) {
                d.maceCooldownUntil = 0L;
                player.setCooldown(Material.MACE, 0);
                player.sendMessage(ChatColor.GREEN + "Your mace is ready!");
                saveAll();
            }
            return;
        }
        int ticks = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, (remaining * 20L + 999L) / 1000L));
        player.setCooldown(Material.MACE, ticks);
        scheduleMaceReadyNotification(player, d.maceCooldownUntil);
    }

    private void scheduleMaceReadyNotification(Player player, long expectedUntil) {
        long remaining = expectedUntil - System.currentTimeMillis();
        long delayTicks = Math.max(1L, (remaining * 20L + 999L) / 1000L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            PlayerData d = profile(player.getUniqueId());
            if (d.maceCooldownUntil != expectedUntil) return;
            long left = expectedUntil - System.currentTimeMillis();
            if (left > 0L) {
                scheduleMaceReadyNotification(player, expectedUntil);
                return;
            }
            d.maceCooldownUntil = 0L;
            player.setCooldown(Material.MACE, 0);
            player.sendMessage(ChatColor.GREEN + "Your mace is ready!");
            saveAll();
        }, delayTicks);
    }

    @EventHandler public void onDamage(EntityDamageByEntityEvent e) {
        if (e.isCancelled() || !(e.getEntity() instanceof LivingEntity victimEntity)) return;
        Player victim = victimEntity instanceof Player player ? player : null;
        Player attacker = resolvePlayerAttacker(e.getDamager());
        if (victim != null && attacker != null && getConfig().getBoolean("settings.trust.enabled", true)
                && getConfig().getBoolean("settings.trust.protect-all-pvp", true)
                && trusted(attacker.getUniqueId(), victim.getUniqueId())) { e.setCancelled(true); return; }
        if (victim != null) {
            PlayerData victimData = profile(victim.getUniqueId());
            if (victimData.anomaly.equals("LUCK") && attacker != null && !attacker.equals(victim)
                    && System.currentTimeMillis() >= luckyDodgeReadyAt.getOrDefault(victim.getUniqueId(), 0L)
                    && Math.random() < Math.max(0.0, Math.min(1.0, getConfig().getDouble("settings.luck.lucky-dodge-chance", .08)))) {
                luckyDodgeReadyAt.put(victim.getUniqueId(), System.currentTimeMillis()
                        + Math.max(1L, getConfig().getLong("settings.luck.lucky-dodge-cooldown-seconds", 4L)) * 1000L);
                e.setCancelled(true);
                spawnParticle(Particle.END_ROD, victim.getLocation().add(0,1,0), 24,.55,.8,.55,.08);
                spawnParticle(Particle.FIREWORK, victim.getLocation().add(0,1,0), 10,.35,.5,.35,.04);
                playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP,.8f,1.8f);
                return;
            }
            if (victimData.anomaly.equals("NATURE") && attacker != null && !attacker.equals(victim)
                    && Math.random() < Math.max(0.0, Math.min(1.0, getConfig().getDouble("settings.nature.living-roots-chance", .20)))) {
                attacker.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,40,1,true,false,true));
                spawnParticle(Particle.CHERRY_LEAVES, attacker.getLocation().add(0,1,0),24,.5,.8,.5,.02);
                spawnParticle(Particle.COMPOSTER, attacker.getLocation(),14,.4,.2,.4,.02);
            }
            if(rimebrandCasters.containsKey(victim.getUniqueId())) { int stacks=rimebrandStacks.merge(victim.getUniqueId(),1,Integer::sum); fx.rimebrand(victim.getLocation(),stacks); if(stacks>=5){Player caster=Bukkit.getPlayer(rimebrandCasters.remove(victim.getUniqueId()));rimebrandStacks.remove(victim.getUniqueId());if(caster!=null)damage(caster,victim,getConfig().getDouble("settings.abilities.frost.rimebrand.shatter-damage",8));fx.rimebrandShatter(victim.getLocation());} }

            if (attacker != null && !attacker.equals(victim) && !shieldProcessing.contains(victim.getUniqueId())) {
                if(stoneguardUntil.getOrDefault(victim.getUniqueId(),0L)>System.currentTimeMillis())e.setDamage(e.getDamage()*.45);
                if(victimData.anomaly.equals("LIGHT")&&victimData.stage>=3)reversalStored.merge(victim.getUniqueId(),e.getDamage(),(x,y)->Math.min(getConfig().getDouble("settings.abilities.light.divine-reversal.storage-cap",24),x+y));
                if (victimData.anomaly.equals("AIR") && victimData.stage >= 2 && e.getDamager() instanceof Projectile) {
                    double reduction = Math.max(0, Math.min(.90, getConfig().getDouble("settings.air.stage-2-projectile-reduction", .30)));
                    e.setDamage(e.getDamage() * (1.0 - reduction));
                    fx.airDeflect(victim.getLocation());
                }
                if (victimData.voltageHitStacks > 0) {
                    victimData.voltageHitStacks = 0;
                    updateVoidAttributes(victim);
                    fx.fizzle(victim.getLocation().add(0, 1, 0));
                }
                PlayerData attackingData = profile(attacker.getUniqueId());
                if (attackingData.anomaly.equals("VOLTAGE") && attackingData.stage >= 1) {
                    int cap = Math.max(1, getConfig().getInt("settings.voltage.combo-speed-max-stacks", 5));
                    attackingData.voltageHitStacks = Math.min(cap, attackingData.voltageHitStacks + 1);
                    updateVoidAttributes(attacker);
                    fx.comboHit(attacker.getLocation().add(0, 1, 0));
                }
            }
            if (victimData.anomaly.equals("VOLTAGE") && victimData.stage >= 2
                    && System.currentTimeMillis() >= victimData.shieldReadyAt
                    && !shieldProcessing.contains(victim.getUniqueId())) {
                victimData.shieldReadyAt = System.currentTimeMillis() + Math.max(1, getConfig().getLong("settings.voltage.arc-shield-cooldown-seconds", 18)) * 1000L;
                double reduction = Math.max(0, Math.min(.95, getConfig().getDouble("settings.voltage.arc-shield-reduction", .5)));
                e.setDamage(e.getDamage() * (1.0 - reduction));
                double shock = Math.max(0, getConfig().getDouble("settings.voltage.arc-shield-shock-damage", 2.0));
                fx.arcShield(victim, victim.getLocation().add(0, 1, 0));
                playSound(victim.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, .6f, 1.7f);
                if (attacker != null && shock > 0 && canAbilityTarget(victim, attacker)) {
                    shieldProcessing.add(victim.getUniqueId()); shieldProcessing.add(attacker.getUniqueId());
                    try { attacker.damage(shock, victim); }
                    finally { shieldProcessing.remove(victim.getUniqueId()); shieldProcessing.remove(attacker.getUniqueId()); }
                }
            }
        }
        if (attacker == null) return;
        PlayerData attackerData = profile(attacker.getUniqueId());
        if (attackerData.anomaly.equals("PYRO") && attackerData.stage >= 3
                && e.getDamager() instanceof Player && victim != null
                && canAbilityTarget(attacker, victim)
                && Math.random() < Math.max(0.0, Math.min(1.0, getConfig().getDouble("settings.pyro.burning-touch-chance", 0.25)))) {
            int burnTicks = Math.max(1, getConfig().getInt("settings.pyro.burning-touch-seconds", 3)) * 20;
            victim.setFireTicks(Math.max(victim.getFireTicks(), burnTicks));
            fx.pyroIgnite(victim.getLocation().add(0, 1, 0));
        }
        if (attackerData.anomaly.equals("VOID") && attackerData.stage >= 3
                && Math.random() < Math.max(0, Math.min(1, getConfig().getDouble("settings.void.dark-matter-chance", .12)))) {
            e.setDamage(e.getDamage() + Math.max(0, getConfig().getDouble("settings.void.dark-matter-bonus-damage", 2.5)));
            fx.darkMatter(victimEntity.getLocation());
        }
        if (abilityDamageCasters.contains(attacker.getUniqueId()) && attackerData.anomaly.equals("VOLTAGE") && attackerData.stage >= 3
                && Math.random() < Math.max(0, Math.min(1, getConfig().getDouble("settings.voltage.overload-chance", .15)))) {
            e.setDamage(e.getDamage() + Math.max(0, getConfig().getDouble("settings.voltage.overload-bonus-damage", 2.5)));
            fx.overload(victimEntity.getLocation());
        }
        if (attackerData.anomaly.equals("LUCK") && attackerData.stage >= 2
                && Math.random() < Math.max(0, Math.min(1, getConfig().getDouble("settings.luck.lucky-break-chance", .15)))) {
            e.setDamage(e.getDamage() + Math.max(0, getConfig().getDouble("settings.luck.lucky-break-bonus-damage", 2.0)));
            spawnDust(victimEntity.getLocation(), 18, .35, .45, .35, Color.fromRGB(255, 205, 65), 1.3f);
        }
        if (abilityDamageCasters.contains(attacker.getUniqueId()) && attackerData.anomaly.equals("LUCK") && attackerData.stage >= 3
                && Math.random() < Math.max(0, Math.min(1, getConfig().getDouble("settings.luck.sevens-favor-chance", .15)))) {
            e.setDamage(e.getDamage() + Math.max(0, getConfig().getDouble("settings.luck.sevens-favor-bonus-damage", 3.5)));
            spawnParticle(Particle.FIREWORK, victimEntity.getLocation(), 24, .45, .6, .45, .08);
            spawnDust(victimEntity.getLocation(), 20, .4, .5, .4, Color.fromRGB(255, 190, 45), 1.6f);
            playSound(victimEntity.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, .65f, 1.9f);
        }
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEarthArmorDamageMonitor(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!profile(player.getUniqueId()).anomaly.equals("EARTH")) return;
        if (player.getHealth() - event.getFinalDamage() > 4.0) return;
        Bukkit.getScheduler().runTask(this, () -> tryActivateNetherforgedArmor(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSecondDawn(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player player)) return;
        PlayerData d = profile(player.getUniqueId());
        if (!d.anomaly.equals("LIGHT") || d.stage < 3
                || System.currentTimeMillis() < secondDawnReadyAt.getOrDefault(player.getUniqueId(),0L)
                || event.getFinalDamage() < player.getHealth()) return;
        secondDawnReadyAt.put(player.getUniqueId(), System.currentTimeMillis()+180_000L);
        event.setCancelled(true); player.setHealth(Math.min(player.getMaxHealth(),4.0));
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE,100,1,true,false,false));
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.ABSORPTION,100,1,true,false,false));
        spawnParticle(Particle.TOTEM_OF_UNDYING,player.getLocation().add(0,1,0),70,1.1,1.2,1.1,.12);
        spawnParticle(Particle.END_ROD,player.getLocation().add(0,1,0),45,.8,1,.8,.08);
        playSound(player.getLocation(),Sound.ITEM_TOTEM_USE,1,1); tell(player,"&eSecond Dawn saved you from a lethal hit!");
    }

    @EventHandler public void onEnvironmentalDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e instanceof EntityDamageByEntityEvent || !(e.getEntity() instanceof Player victim)) return;
        PlayerData d = profile(victim.getUniqueId());
        if (d.anomaly.equals("PYRO") && (e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FIRE
                || e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FIRE_TICK
                || e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.LAVA
                || e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.HOT_FLOOR
                || e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.CAMPFIRE)) {
            e.setCancelled(true); victim.setFireTicks(0); return;
        }
        if (d.anomaly.equals("AIR") && e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL) {
            e.setCancelled(true);
            if (d.stage >= 2 && victim.getFallDistance() >= getConfig().getDouble("settings.air.stage-2-landing-burst-min-fall", 5.0)) {
                double radius = getConfig().getDouble("settings.air.stage-2-landing-burst-radius", 4.0);
                double push = finiteOr(getConfig().getDouble("settings.air.stage-2-landing-burst-knockback", .85), .85);
                Location center = victim.getLocation();
                for (Player target : targetsAt(victim, center, radius)) {
                    Vector away = target.getLocation().toVector().subtract(center.toVector());
                    if (away.lengthSquared() > 0.0001) target.setVelocity(away.normalize().multiply(push).setY(.30));
                }
                fx.airLandingBurst(center, radius);
                playSound(center, Sound.ENTITY_PHANTOM_FLAP, .9f, .75f);
            }
            return;
        }
        if (d.voltageHitStacks > 0) {
            d.voltageHitStacks = 0;
            updateVoidAttributes(victim);
            fx.fizzle(victim.getLocation().add(0, 1, 0));
        }
        if (!d.anomaly.equals("VOLTAGE") || d.stage < 2 || System.currentTimeMillis() < d.shieldReadyAt
                || shieldProcessing.contains(victim.getUniqueId())) return;
        d.shieldReadyAt = System.currentTimeMillis() + Math.max(1, getConfig().getLong("settings.voltage.arc-shield-cooldown-seconds", 18)) * 1000L;
        double reduction = Math.max(0, Math.min(.95, getConfig().getDouble("settings.voltage.arc-shield-reduction", .5)));
        e.setDamage(e.getDamage() * (1.0 - reduction));
        fx.arcShield(victim, victim.getLocation().add(0, 1, 0));
        playSound(victim.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, .6f, 1.7f);
    }

    private Player resolvePlayerAttacker(Entity source) {
        if (source instanceof Player p) return p;
        if (source instanceof Projectile projectile && projectile.getShooter() instanceof Player p) return p;
        if (source instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        if (source instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) return p;
        return null;
    }

    private String abilityForInput(PlayerData d, String input) {
        int slot = input.equals("left") ? 1 : input.equals("right") ? 2 : 3;
        String configured = d.abilitySlots.get(slot);
        if (configured != null) return (slot != 3 || d.stage >= 3) && abilityAllowed(d.anomaly, configured) && d.stage >= requiredStage(configured) ? configured : null;
        if (d.anomaly.equals("VOID")) {
            if (d.stage <= 1) return input.equals("left") ? "void-collapse" : null;
            if (d.stage == 2) return input.equals("left") ? "void-collapse" : input.equals("right") ? "void-step" : null;
            return input.equals("left") ? "void-collapse" : input.equals("right") ? "void-step" : input.equals("offhand") ? "void-domain" : null;
        }
        if (d.anomaly.equals("AIR")) {
            if (d.stage <= 1) return input.equals("left") ? "air-dash" : null;
            if (d.stage == 2) return input.equals("left") ? "air-dash" : input.equals("right") ? "gale-burst" : null;
            return input.equals("left") ? "air-dash" : input.equals("right") ? "gale-burst" : input.equals("offhand") ? "tempest-slam" : null;
        }
        if (d.anomaly.equals("PYRO")) {
            if (d.stage <= 1) return input.equals("left") ? "flame-burst" : null;
            if (d.stage == 2) return input.equals("left") ? "flame-burst" : input.equals("right") ? "magma-eruption" : null;
            return input.equals("left") ? "flame-burst" : input.equals("right") ? "magma-eruption" : input.equals("offhand") ? "meteor-crash" : null;
        }
        if (d.anomaly.equals("VOLTAGE")) {
            if (d.stage <= 1) return input.equals("left") ? "lightning-strike" : null;
            if (d.stage == 2) return input.equals("left") ? "lightning-strike" : input.equals("right") ? "flash-dash" : null;
            return input.equals("left") ? "lightning-strike" : input.equals("right") ? "thunder-dash" : input.equals("offhand") ? "godstrike" : null;
        }
        if (d.anomaly.equals("FROST")) return input.equals("left") ? "rimebrand" : input.equals("right") && d.stage>=2 ? "crystal-arsenal" : input.equals("offhand") && d.stage>=3 ? "glacial-cataclysm" : null;
        if (d.anomaly.equals("EARTH")) return input.equals("left") ? "stoneguard" : input.equals("right") && d.stage>=2 ? "faultline" : input.equals("offhand") && d.stage>=3 ? "titans-grasp" : null;
        if (d.anomaly.equals("NATURE")) return input.equals("left") ? "seed-of-ruin" : input.equals("right") && d.stage>=2 ? "verdant-sanctuary" : input.equals("offhand") && d.stage>=3 ? "apex-bloom" : null;
        if (d.anomaly.equals("LIGHT")) return input.equals("left") ? "revelation" : input.equals("right") && d.stage>=2 ? "radiant-sanctuary" : input.equals("offhand") && d.stage>=3 ? "divine-reversal" : null;
        if (d.anomaly.equals("LUCK")) return input.equals("left") ? "loaded-shot" : input.equals("right") && d.stage>=2 ? "fates-gamble" : input.equals("offhand") && d.stage>=3 ? "jackpot" : null;
        return null;
    }

    private void activateInput(Player p, String input) {
        PlayerData d = profile(p.getUniqueId());
        if (d.anomaly.isBlank() || debounceAbility(p)) return;
        EquipmentSlot requiredHand = input.equals("offhand") ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        if (!isHoldingMatchingAnomaly(p, requiredHand)) {
            tell(p, input.equals("offhand")
                    ? "&cPut your matching Anomaly in your offhand to use its third ability."
                    : "&cHold your matching Anomaly in your main hand to use abilities.");
            return;
        }
        String ability = abilityForInput(d, input);
        if (ability == null) {
            tell(p, "&cThat ability unlocks at a higher Anomaly stage.");
            return;
        }
        cast(p, ability);
    }

    private boolean itemHasRightClickUse(org.bukkit.inventory.ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        Material type = item.getType();
        if (type.isEdible() || type.isBlock()) return true;
        return switch (type) {
            case POTION, SPLASH_POTION, LINGERING_POTION, MILK_BUCKET, HONEY_BOTTLE,
                    SHIELD, BOW, CROSSBOW, TRIDENT, FISHING_ROD, FLINT_AND_STEEL,
                    FIRE_CHARGE, SPYGLASS, GOAT_HORN, BRUSH, CARROT_ON_A_STICK,
                    WARPED_FUNGUS_ON_A_STICK, ELYTRA, WIND_CHARGE, BUCKET,
                    WATER_BUCKET, LAVA_BUCKET, POWDER_SNOW_BUCKET, AXOLOTL_BUCKET,
                    COD_BUCKET, SALMON_BUCKET, PUFFERFISH_BUCKET, TROPICAL_FISH_BUCKET,
                    TADPOLE_BUCKET -> true;
            default -> false;
        };
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAbilityInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        boolean left = event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK;
        boolean right = event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            if (right && profile(player.getUniqueId()).stage >= 3
                    && isHoldingMatchingAnomaly(player, EquipmentSlot.OFF_HAND)) {
                event.setCancelled(true);
                activateInput(player, "offhand");
            }
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (left && isHoldingMatchingAnomaly(player, EquipmentSlot.HAND)) {
            event.setCancelled(true);
            activateInput(player, "left");
            return;
        }
        if (right && isHoldingMatchingAnomaly(player, EquipmentSlot.HAND)) {
            event.setCancelled(true);
            activateInput(player, "right");
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onAbilityEntityAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent event) {
        Player player = event.getPlayer();
        if (!isHoldingMatchingAnomaly(player, EquipmentSlot.HAND)) return;
        event.setCancelled(true);
        activateInput(player, "left");
    }

    @EventHandler public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getItem() == null || !e.getItem().hasItemMeta()) return;
        String kind = e.getItem().getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        if (kind == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer(); PlayerData d = profile(p.getUniqueId());
        if (kind.equals("REROLL")) { if (d.anomaly.isBlank()) { tell(p, "&cYou do not have an Anomaly."); return; } if (d.pendingReroll || rollingPlayers.contains(p.getUniqueId())) { tell(p, "&cA reroll is already in progress."); return; } consumeOne(e.getItem(), p); beginReroll(p); }
        else if (kind.startsWith("UPGRADER_")) {
            int target = Integer.parseInt(kind.substring("UPGRADER_".length()));
            if (d.anomaly.isBlank() || target != d.stage + 1 || target > 3) { tell(p, "&cThat upgrader cannot be used right now."); return; }
            consumeOne(e.getItem(), p); evolve(p, target); saveAll();
        }
    }

    private void consumeOne(org.bukkit.inventory.ItemStack item, Player p) {
        if (item.getAmount() <= 1) p.getInventory().removeItem(item); else item.setAmount(item.getAmount() - 1);
    }

    private String resourcePackModel(String kind) {
        return switch (kind) {
            case "ANOMALY_VOID" -> "void_anomaly";
            case "ANOMALY_VOLTAGE" -> "voltage_anomaly";
            case "ANOMALY_AIR" -> "air_anomaly";
            case "ANOMALY_PYRO" -> "pyro_anomaly";
            case "ANOMALY_FROST" -> "frost_anomaly";
            case "ANOMALY_EARTH" -> "earth_anomaly";
            case "ANOMALY_NATURE" -> "nature_anomaly";
            case "ANOMALY_LIGHT" -> "light_anomaly";
            case "ANOMALY_LUCK" -> "luck_anomaly";
            case "REROLL" -> "reroll_token";
            case "UPGRADER_2" -> "stage_2_upgrader";
            case "UPGRADER_3" -> "stage_3_upgrader";
            case "FRAGMENT" -> "anomaly_fragment";
            case "CRYSTAL" -> "void_crystal";
            case "CORE" -> "ancient_core";
            default -> null;
        };
    }

    private org.bukkit.inventory.ItemStack customItem(String kind) {
        Material material = kind.startsWith("ANOMALY_") || kind.equals("REROLL") ? Material.AMETHYST_SHARD : Material.NETHER_STAR;
        org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(material);
        var meta = item.getItemMeta();
        String name = switch (kind) { case "ANOMALY_VOID" -> "&5&lVOID Anomaly"; case "ANOMALY_VOLTAGE" -> "&e&lVOLTAGE Anomaly"; case "ANOMALY_AIR" -> "&b&lAIR Anomaly"; case "ANOMALY_PYRO" -> "&c&lPYRO Anomaly"; case "ANOMALY_FROST" -> "&b&lFROST Anomaly"; case "ANOMALY_EARTH" -> "&6&lEARTH Anomaly"; case "ANOMALY_NATURE" -> "&a&lNATURE Anomaly"; case "ANOMALY_LIGHT" -> "&e&lLIGHT Anomaly"; case "ANOMALY_LUCK" -> "&6&lLUCK Anomaly"; case "REROLL" -> "&5Anomaly Reroll Token"; case "UPGRADER_2" -> "&dStage 2 Anomaly Upgrader"; case "UPGRADER_3" -> "&5Stage 3 Anomaly Upgrader"; case "FRAGMENT" -> "&dAnomaly Fragment"; case "CRYSTAL" -> "&5Void Crystal"; default -> "&6Ancient Core"; };
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        String model = resourcePackModel(kind);
        if (model != null) meta.setItemModel(new NamespacedKey("anomalysmp", model));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, kind);
        item.setItemMeta(meta); return item;
    }

    private boolean abilityAllowed(String anomaly, String ability) {
        if(anomaly.equals("VOID"))return Set.of("void-collapse","void-step","void-domain").contains(ability);
        if(anomaly.equals("VOLTAGE"))return Set.of("lightning-strike","lightning-strike-plus","flash-dash","thunderstorm","thunder-dash","godstrike").contains(ability);
        if(anomaly.equals("AIR"))return Set.of("air-dash","gale-burst","tempest-slam").contains(ability);
        if(anomaly.equals("PYRO"))return Set.of("flame-burst","magma-eruption","meteor-crash").contains(ability);
        if(anomaly.equals("FROST"))return Set.of("rimebrand","crystal-arsenal","glacial-cataclysm").contains(ability);
        if(anomaly.equals("EARTH"))return Set.of("stoneguard","faultline","titans-grasp").contains(ability);
        if(anomaly.equals("NATURE"))return Set.of("seed-of-ruin","verdant-sanctuary","apex-bloom").contains(ability);
        if(anomaly.equals("LIGHT"))return Set.of("revelation","radiant-sanctuary","divine-reversal").contains(ability);
        if(anomaly.equals("LUCK"))return Set.of("loaded-shot","fates-gamble","jackpot").contains(ability);
        return false;
    }
    private void registerRecipes() {
        Bukkit.removeRecipe(stage2RecipeKey); Bukkit.removeRecipe(stage3RecipeKey);
        if (!getConfig().getBoolean("settings.recipes.enabled", true)) return;
        ShapedRecipe stage2 = new ShapedRecipe(stage2RecipeKey, customItem("UPGRADER_2"));
        stage2.shape("FCF", "CAC", "FCF");
        stage2.setIngredient('F', new RecipeChoice.ExactChoice(customItem("FRAGMENT")));
        stage2.setIngredient('C', new RecipeChoice.ExactChoice(customItem("CRYSTAL")));
        stage2.setIngredient('A', new RecipeChoice.ExactChoice(customItem("CORE")));
        Bukkit.addRecipe(stage2);
        ShapedRecipe stage3 = new ShapedRecipe(stage3RecipeKey, customItem("UPGRADER_3"));
        stage3.shape("CFC", "FAF", "CFC");
        stage3.setIngredient('F', new RecipeChoice.ExactChoice(customItem("FRAGMENT")));
        stage3.setIngredient('C', new RecipeChoice.ExactChoice(customItem("CRYSTAL")));
        stage3.setIngredient('A', new RecipeChoice.ExactChoice(customItem("CORE")));
        Bukkit.addRecipe(stage3);
    }
    private int countCustomItems(org.bukkit.inventory.ItemStack[] stacks, String kind) {
        int count = 0;
        for (org.bukkit.inventory.ItemStack stack : stacks) {
            if (stack == null || !stack.hasItemMeta()) continue;
            if (kind.equals(stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING))) count += stack.getAmount();
        }
        return count;
    }
    private void consumeMatrixItems(CraftingInventory inventory, String kind, int amount) {
        org.bukkit.inventory.ItemStack[] matrix = inventory.getMatrix();
        for (int i = 0; i < matrix.length && amount > 0; i++) {
            org.bukkit.inventory.ItemStack stack = matrix[i];
            if (stack == null || !stack.hasItemMeta()) continue;
            if (!kind.equals(stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING))) continue;
            int take = Math.min(amount, stack.getAmount()); amount -= take;
            if (take == stack.getAmount()) matrix[i] = null; else stack.setAmount(stack.getAmount() - take);
        }
        inventory.setMatrix(matrix);
    }
    @EventHandler public void onCustomCraft(CraftItemEvent e) {
        if (Arrays.stream(e.getInventory().getMatrix()).anyMatch(this::isAnomalyItem)) { e.setCancelled(true); return; }
        if (!(e.getRecipe() instanceof ShapedRecipe recipe)) return;
        if (!getConfig().getBoolean("settings.recipes.enabled", true)) { e.setCancelled(true); if (e.getWhoClicked() instanceof Player p) tell(p, "&cAnomaly crafting is disabled."); return; }
        boolean stage2 = recipe.getKey().equals(stage2RecipeKey), stage3 = recipe.getKey().equals(stage3RecipeKey);
        if (!stage2 && !stage3) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;
        String tier = stage2 ? "stage-2" : "stage-3";
        int fragments = Math.max(0, getConfig().getInt("settings.recipes." + tier + "-fragments", stage2 ? 15 : 30));
        int crystals = Math.max(0, getConfig().getInt("settings.recipes." + tier + "-crystals", stage2 ? 10 : 20));
        int cores = Math.max(0, getConfig().getInt("settings.recipes." + tier + "-cores", stage2 ? 3 : 6));
        org.bukkit.inventory.ItemStack[] matrix = e.getInventory().getMatrix();
        if (countCustomItems(matrix, "FRAGMENT") < fragments || countCustomItems(matrix, "CRYSTAL") < crystals || countCustomItems(matrix, "CORE") < cores) {
            tell(player, "&cThis recipe requires " + fragments + " Fragments, " + crystals + " Void Crystals, and " + cores + " Ancient Cores."); return;
        }
        consumeMatrixItems(e.getInventory(), "FRAGMENT", fragments);
        consumeMatrixItems(e.getInventory(), "CRYSTAL", crystals);
        consumeMatrixItems(e.getInventory(), "CORE", cores);
        org.bukkit.inventory.ItemStack output = customItem(stage2 ? "UPGRADER_2" : "UPGRADER_3");
        Map<Integer, org.bukkit.inventory.ItemStack> leftovers = player.getInventory().addItem(output);
        leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        tell(player, "&aCrafted a " + (stage2 ? "Stage 2" : "Stage 3") + " Anomaly Upgrader.");
        fx.craftSuccess(player);
    }

    private void loadTraderState() {
        if (!traderFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(traderFile);
        String worldName = y.getString("world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) return;
        traderLocation = new Location(world, y.getDouble("x"), y.getDouble("y"), y.getDouble("z"),
                (float) y.getDouble("yaw"), (float) y.getDouble("pitch"));
        traderShouldSpawn = y.getBoolean("spawned", false);
        if (!traderShouldSpawn) return;
        String uuid = y.getString("uuid");
        if (uuid != null) try { traderUuid = UUID.fromString(uuid); } catch (IllegalArgumentException ignored) { traderUuid = null; }
    }
    private void saveTraderState(boolean spawned) {
        if (traderFile == null) return;
        YamlConfiguration y = new YamlConfiguration();
        y.set("spawned", spawned && traderLocation != null);
        if (traderLocation != null && traderLocation.getWorld() != null) {
            y.set("world", traderLocation.getWorld().getName()); y.set("x", traderLocation.getX());
            y.set("y", traderLocation.getY()); y.set("z", traderLocation.getZ());
            y.set("yaw", traderLocation.getYaw()); y.set("pitch", traderLocation.getPitch());
        }
        if (traderUuid != null && spawned) y.set("uuid", traderUuid.toString());
        File target = traderFile; File folder = getDataFolder(); java.util.logging.Logger logger = getLogger();
        storageExecutor.execute(() -> writeYamlAtomically(target, y, logger, "Trader data"));
    }
    private void spawnTrader(Location location) {
        if (location == null || location.getWorld() == null) return;
        if (traderUuid != null) { Entity old = Bukkit.getEntity(traderUuid); if (old != null) old.remove(); }
        Villager villager = location.getWorld().spawn(location, Villager.class, v -> {
            v.setAI(false); v.setInvulnerable(true); v.setCollidable(false); v.setPersistent(true);
            v.setRemoveWhenFarAway(false); v.setCanPickupItems(false); v.setSilent(true);
            v.setProfession(Villager.Profession.CLERIC); v.setVillagerLevel(5);
            v.setCustomName(ChatColor.DARK_PURPLE + "Anomaly Trader"); v.setCustomNameVisible(true);
            v.getPersistentDataContainer().set(traderKey, PersistentDataType.BYTE, (byte) 1);
        });
        traderUuid = villager.getUniqueId(); traderLocation = villager.getLocation().clone(); traderShouldSpawn = true; saveTraderState(true);
    }
    private void restoreTrader() {
        if (!traderShouldSpawn || traderLocation == null) return;
        traderLocation.getChunk().load();
        if (traderUuid != null) { Entity existing = Bukkit.getEntity(traderUuid); if (existing instanceof Villager v && v.isValid()) return; }
        spawnTrader(traderLocation);
    }
    private void removeTrader() {
        if (traderLocation != null) traderLocation.getChunk().load();
        if (traderUuid != null) { Entity entity = Bukkit.getEntity(traderUuid); if (entity != null) entity.remove(); }
        traderUuid = null; traderShouldSpawn = false; saveTraderState(false);
    }
    private boolean isTrader(Entity entity) {
        return entity.getPersistentDataContainer().has(traderKey, PersistentDataType.BYTE);
    }
    private void tickTraderEffects() {
        if (traderUuid == null) return;
        Entity entity = Bukkit.getEntity(traderUuid);
        if (!(entity instanceof Villager villager) || !villager.isValid()) return;
        villager.setVelocity(new Vector(0, 0, 0));
        Location center = villager.getLocation().add(0, 1.1, 0);
        fx.traderAmbient(center);
    }
    private void openTrader(Player player) {
        TraderHolder holder = new TraderHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27, traderTitle);
        holder.inventory = inventory;
        inventory.setItem(10, traderOffer("REROLL", "&5Anomaly Reroll Token", Material.NETHERITE_INGOT, 38, 1));
        inventory.setItem(12, traderOffer("FRAGMENT", "&dAnomaly Fragments x5", Material.DIAMOND_BLOCK, 16, 5));
        inventory.setItem(14, traderOffer("CRYSTAL", "&bVoid Crystals x2", Material.NETHERITE_INGOT, 8, 2));
        inventory.setItem(16, traderOffer("CORE", "&6Ancient Core", Material.NETHERITE_INGOT, 8, 1));
        player.openInventory(inventory);
    }
    private org.bukkit.inventory.ItemStack traderOffer(String kind, String name, Material payment, int cost, int quantity) {
        org.bukkit.inventory.ItemStack item = customItem(kind);
        item.setAmount(quantity);
        var meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        meta.setLore(List.of(ChatColor.GRAY + "Cost: " + ChatColor.WHITE + cost + " "
                        + payment.name().toLowerCase(Locale.ROOT).replace('_', ' '),
                ChatColor.YELLOW + "Click to purchase"));
        item.setItemMeta(meta);
        return item;
    }
    private boolean hasMaterial(Player player, Material material, int amount) {
        int found = 0;
        for (org.bukkit.inventory.ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == material) found += stack.getAmount();
        }
        return found >= amount;
    }
    private void consumeMaterial(Player player, Material material, int amount) {
        for (int slot = 0; slot < player.getInventory().getStorageContents().length && amount > 0; slot++) {
            org.bukkit.inventory.ItemStack stack = player.getInventory().getItem(slot);
            if (stack == null || stack.getType() != material) continue;
            int take = Math.min(amount, stack.getAmount());
            amount -= take;
            if (take == stack.getAmount()) player.getInventory().setItem(slot, null);
            else stack.setAmount(stack.getAmount() - take);
        }
    }
    private boolean canFitItem(Player player, org.bukkit.inventory.ItemStack item) {
        org.bukkit.inventory.ItemStack[] current = player.getInventory().getStorageContents();
        org.bukkit.inventory.ItemStack[] snapshot = new org.bukkit.inventory.ItemStack[current.length];
        for (int slot = 0; slot < current.length; slot++)
            snapshot[slot] = current[slot] == null ? null : current[slot].clone();
        Map<Integer, org.bukkit.inventory.ItemStack> leftovers = player.getInventory().addItem(item.clone());
        player.getInventory().setStorageContents(snapshot);
        return leftovers.isEmpty();
    }
    private void purchaseTraderItem(Player player, String kind) {
        Material payment;
        int cost;
        int quantity = 1;
        switch (kind) {
            case "REROLL" -> { payment = Material.NETHERITE_INGOT; cost = 38; }
            case "FRAGMENT" -> { payment = Material.DIAMOND_BLOCK; cost = 16; quantity = 5; }
            case "CRYSTAL" -> { payment = Material.NETHERITE_INGOT; cost = 8; quantity = 2; }
            case "CORE" -> { payment = Material.NETHERITE_INGOT; cost = 8; }
            case "UPGRADER_2", "UPGRADER_3" -> { return; }
            default -> { return; }
        }
        if (!getConfig().getBoolean("settings.trader.enabled", true)) { tell(player, "&cThe Trader is disabled."); return; }
        if (cost <= 0) { tell(player, "&cThis item has no price configured yet."); return; }
        org.bukkit.inventory.ItemStack reward = customItem(kind);
        reward.setAmount(quantity);
        if (!hasMaterial(player, payment, cost)) {
            tell(player, "&cYou need " + cost + " " + payment.name().toLowerCase(Locale.ROOT).replace('_', ' ') + ".");
            return;
        }
        if (!canFitItem(player, reward)) { tell(player, "&cMake room in your inventory first."); return; }
        consumeMaterial(player, payment, cost);
        player.getInventory().addItem(reward);
        tell(player, "&aPurchase successful!");
        fx.purchase(player);
    }
    @EventHandler public void onTraderInteract(PlayerInteractEntityEvent e) {
        if (!isTrader(e.getRightClicked())) return;
        e.setCancelled(true);
        if (!getConfig().getBoolean("settings.trader.enabled", true)) { tell(e.getPlayer(), "&cThe Trader is disabled."); return; }
        openTrader(e.getPlayer());
    }
    @EventHandler public void onTraderDamage(org.bukkit.event.entity.EntityDamageEvent e) { if (isTrader(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void onTraderInventoryClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof TraderHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        switch (e.getRawSlot()) {
            case 10 -> purchaseTraderItem(player, "REROLL");
            case 12 -> purchaseTraderItem(player, "FRAGMENT");
            case 14 -> purchaseTraderItem(player, "CRYSTAL");
            case 16 -> purchaseTraderItem(player, "CORE");
            default -> { }
        }
    }
    @EventHandler public void onTraderInventoryDrag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof TraderHolder) e.setCancelled(true); }

    private void cast(Player p, String ability) {
        PlayerData d = profile(p.getUniqueId());
        if (d.anomaly.isBlank()) { tell(p, "&cYou do not have an Anomaly."); return; }
        String a = ability.toLowerCase(Locale.ROOT).replace('_', '-');
        if (!abilityAllowed(d.anomaly, a)) { tell(p, "&cThat ability does not belong to your Anomaly."); return; }
        int required = requiredStage(a);
        if (d.stage < required) { tell(p, "&cThat ability requires Stage " + required + "."); return; }
        Set<Integer> before=new HashSet<>();
        for(org.bukkit.scheduler.BukkitTask task:Bukkit.getScheduler().getPendingTasks()) if(task.getOwner().equals(this)) before.add(task.getTaskId());
        if (d.anomaly.equals("VOID")) castVoid(p, a, d);
        else if (d.anomaly.equals("VOLTAGE")) castVoltage(p, a, d);
        else if (d.anomaly.equals("AIR")) castAir(p, a, d);
        else if (d.anomaly.equals("PYRO")) castPyro(p, a, d);
        else if (Set.of("FROST","EARTH","NATURE","LIGHT","LUCK").contains(d.anomaly)) castNewAnomaly(p,a,d);
        else tell(p, "&cUnknown Anomaly.");
        for(org.bukkit.scheduler.BukkitTask task:Bukkit.getScheduler().getPendingTasks()) {
            if(task.getOwner().equals(this)&&!before.contains(task.getTaskId())) trackPlayerAbilityTask(p,task);
        }
    }

    private boolean ready(Player p, PlayerData d, String key, int seconds) {
        long now = System.currentTimeMillis(), until = d.abilityCooldowns.getOrDefault(key, 0L);
        if (until > now) { tell(p, "&c" + ((until - now + 999) / 1000) + "s cooldown remaining."); return false; }
        if (!beginAbilityLockout(p, d, now)) return false;
        int safeSeconds = Math.max(0, seconds);
        d.abilityCooldowns.put(key, now + safeSeconds * 1000L);
        saveAll();
        return true;
    }
    private boolean beginAbilityLockout(Player player, PlayerData data, long now) {
        long remaining = data.abilityLockoutUntil - now;
        if (remaining > 0L) {
            tell(player, "&cAbility swap locked for " + String.format(Locale.US, "%.1f", remaining / 1000.0) + "s.");
            return false;
        }
        double seconds = getConfig().getDouble("settings.pvp.ability-global-lockout-seconds", 2.0);
        if (!Double.isFinite(seconds)) seconds = 2.0;
        seconds = Math.max(0.0, Math.min(10.0, seconds));
        data.abilityLockoutUntil = now + Math.round(seconds * 1000.0);
        return true;
    }

    private List<Player> targets(Player p, double radius) { return targetsAt(p, p.getLocation(), radius); }
    private List<Player> targetsAt(Player caster, Location center, double radius) {
        if (caster == null || center == null || center.getWorld() == null || !Double.isFinite(radius) || radius <= 0.0) return List.of();
        double squared = radius * radius;
        return center.getWorld().getNearbyEntities(center, radius, radius, radius).stream()
                .filter(Player.class::isInstance).map(Player.class::cast)
                .filter(target -> canAbilityTarget(caster, target) && target.getWorld().equals(center.getWorld())
                        && target.getLocation().distanceSquared(center) <= squared).toList();
    }
    private double minimumPvpAbilityDamage(Player caster, Player target) {
        PlayerData data = profile(caster.getUniqueId());
        // Minimum post-mitigation hit: Stage 1 = 1.5 hearts, Stage 2 = 2 hearts, Stage 3 = 3 hearts.
        double desiredHealthDamage = data.stage >= 3 ? 6.0 : data.stage == 2 ? 4.0 : 3.0;
        var armorAttribute = target.getAttribute(Attribute.ARMOR);
        var toughnessAttribute = target.getAttribute(Attribute.ARMOR_TOUGHNESS);
        double armor = armorAttribute == null ? 0.0 : Math.max(0.0, armorAttribute.getValue());
        double toughness = toughnessAttribute == null ? 0.0 : Math.max(0.0, toughnessAttribute.getValue());
        int protection = 0;
        for (org.bukkit.inventory.ItemStack piece : target.getInventory().getArmorContents())
            if (piece != null) protection += piece.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROTECTION);
        // Protection contributes one EPF point per level; four Prot IV pieces total 16 EPF.
        double enchantFactor = 1.0 - Math.min(20, protection) * 0.04;
        double resistanceFactor = 1.0;
        var resistance = target.getPotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE);
        if (resistance != null) resistanceFactor = Math.max(0.0, 1.0 - 0.20 * (resistance.getAmplifier() + 1));
        double required = desiredHealthDamage / Math.max(0.01, enchantFactor * resistanceFactor);
        for (int i = 0; i < 8; i++) {
            double effectiveArmor = Math.min(20.0, Math.max(armor / 5.0, armor - required / (2.0 + toughness / 4.0)));
            double armorFactor = 1.0 - effectiveArmor / 25.0;
            required = desiredHealthDamage / Math.max(0.01, armorFactor * enchantFactor * resistanceFactor);
        }
        return Math.min(200.0, Math.max(2.0, required));
    }

    private void damage(Player caster, Player target, double amount) {
        if (canAbilityTarget(caster, target) && Double.isFinite(amount)) {
            // Raise ability hits enough to retain the stage minimum after vanilla armor,
            // toughness, Protection, and Resistance mitigation.
            abilityDamageCasters.add(caster.getUniqueId());
            try { target.damage(Math.max(minimumPvpAbilityDamage(caster, target), amount), caster); }
            finally { abilityDamageCasters.remove(caster.getUniqueId()); }
        }
    }

    private boolean canAbilityTarget(Player caster, Player target) {
        return caster != null && target != null && caster.isOnline() && target.isOnline() && !target.isDead()
                && !target.equals(caster) && target.getGameMode() != GameMode.CREATIVE
                && target.getGameMode() != GameMode.SPECTATOR && target.getWorld().equals(caster.getWorld())
                && !trusted(caster.getUniqueId(), target.getUniqueId());
    }

    private Player rayTarget(Player player, double range) {
        range = Math.max(1.0, finiteOr(range, 32.0));
        Location eye = player.getEyeLocation();
        Vector direction = safeLookDirection(player);
        var entityHit = player.getWorld().rayTraceEntities(eye, direction, range, 0.65,
                entity -> entity instanceof Player target && canAbilityTarget(player, target));
        if (entityHit == null || !(entityHit.getHitEntity() instanceof Player target)) return null;
        var blockHit = player.getWorld().rayTraceBlocks(eye, direction, range,
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (blockHit != null && blockHit.getHitPosition().distanceSquared(eye.toVector())
                < entityHit.getHitPosition().distanceSquared(eye.toVector())) return null;
        return target;
    }

    private double finiteOr(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }

    private boolean isFiniteVector(Vector vector) {
        return vector != null && Double.isFinite(vector.getX()) && Double.isFinite(vector.getY())
                && Double.isFinite(vector.getZ()) && Double.isFinite(vector.lengthSquared());
    }

    private Vector safeLookDirection(Player player) {
        Vector direction = player.getEyeLocation().getDirection();
        if (!isFiniteVector(direction) || direction.lengthSquared() < 1.0E-8) {
            double yaw = Math.toRadians(finiteOr(player.getLocation().getYaw(), 0.0));
            direction = new Vector(-Math.sin(yaw), 0.0, Math.cos(yaw));
        }
        return direction.normalize();
    }
    private void castNewAnomaly(Player p,String a,PlayerData d){
        String path="settings.abilities."+d.anomaly.toLowerCase(Locale.ROOT)+"."+a; if(!ready(p,d,a,getConfig().getInt(path+".cooldown",20)))return;
        Block aimedBlock = p.getTargetBlockExact(28);
        Location c = aimedBlock == null
                ? p.getLocation().clone().add(safeLookDirection(p).multiply(8.0))
                : aimedBlock.getLocation().add(0.5, 1.0, 0.5);
        switch(a){
        case "loaded-shot" -> {
            Player current=rayTarget(p,28); if(current==null){refundCooldown(d,a);tell(p,"&cAim at a player to fire Loaded Shot.");return;}
            Set<UUID> hit=new HashSet<>();
            for(int bounce=0;bounce<3&&current!=null;bounce++){
                hit.add(current.getUniqueId()); Location from=p.getEyeLocation().clone(),to=current.getLocation().clone().add(0,1,0);
                Vector line=to.toVector().subtract(from.toVector());double len=line.length();fx.luckLoadedShot(from,to,bounce);
                if(len>.01){line.normalize();for(double step=0;step<len;step+=.35)spawnDust(from.clone().add(line.clone().multiply(step)),1,0,0,0,Color.fromRGB(255,195,55),1.35f);}
                spawnParticle(Particle.FIREWORK,to,18,.35,.45,.35,.05);spawnParticle(Particle.CRIT,to,12,.3,.4,.3,.1);
                damage(p,current,getConfig().getDouble(path+".damage",7));
                current=targetsAt(p,to,7).stream().filter(q->!hit.contains(q.getUniqueId())).min(Comparator.comparingDouble(q->q.getLocation().distanceSquared(to))).orElse(null);
            } playSound(p.getLocation(),Sound.ENTITY_EXPERIENCE_ORB_PICKUP,1,1.7f);
        }
        case "fates-gamble" -> {
            double radius=Math.max(3,Math.min(9,getConfig().getDouble(path+".radius",6)));Location center=c.clone();int outcome=ThreadLocalRandom.current().nextInt(3);fx.luckFatesGamble(center,radius,outcome);
            spawnDust(center,80,radius*.55,.08,radius*.55,Color.fromRGB(255,195,55),1.6f);
            spawnParticle(Particle.ENCHANT,center.clone().add(0,1,0),55,radius*.5,.8,radius*.5,.4);
            for(int i=0;i<48;i++){double angle=i*Math.PI*2/48;spawnParticle(Particle.END_ROD,center.clone().add(Math.cos(angle)*radius,.15,Math.sin(angle)*radius),1);}
            for(Player target:targetsAt(p,center,radius)){
                if(outcome==0){target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,50,2,true,false,true));damage(p,target,getConfig().getDouble(path+".damage",9));}
                else if(outcome==1){damage(p,target,getConfig().getDouble(path+".jackpot-damage",13));target.setVelocity(target.getVelocity().setY(.45));}
                else{damage(p,target,getConfig().getDouble(path+".shower-damage",8));spawnParticle(Particle.CRIT,target.getLocation().add(0,1,0),32,.7,.8,.7,.15);}
            }spawnParticle(Particle.FIREWORK,center,45,radius*.4,.7,radius*.4,.12);playSound(center,Sound.BLOCK_AMETHYST_BLOCK_CHIME,1,outcome==1?1.8f:1.1f);
        }
        case "jackpot" -> {
            Location center=p.getLocation().clone();double radius=Math.max(4,Math.min(12,getConfig().getDouble(path+".radius",9)));
            spawnDust(center.clone().add(0,2.5,0),110,radius*.55,1.2,radius*.55,Color.fromRGB(255,190,45),1.8f);
            spawnParticle(Particle.ENCHANT,center.clone().add(0,2,0),80,radius*.6,1.2,radius*.6,.5);
            new org.bukkit.scheduler.BukkitRunnable(){int pulse=0;public void run(){if(!p.isOnline()||pulse++>=6){cancel();return;}
                List<Player> nearby=targetsAt(p,center,radius);if(!nearby.isEmpty()){Player target=nearby.get(ThreadLocalRandom.current().nextInt(nearby.size()));Location at=target.getLocation().clone().add(0,.2,0);fx.luckJackpot(at,2.4,pulse,false);
                    p.getWorld().strikeLightningEffect(at);spawnParticle(Particle.FIREWORK,at,26,.45,.6,.45,.08);damage(p,target,getConfig().getDouble(path+".strike-damage",5));}
                for(int i=0;i<32;i++){double angle=i*Math.PI*2/32+pulse*.22;spawnDust(center.clone().add(Math.cos(angle)*radius,2.4,Math.sin(angle)*radius),1,0,0,0,Color.fromRGB(255,205,65),1.4f);}
                if(pulse>=6){for(Player target:targetsAt(p,center,radius))damage(p,target,getConfig().getDouble(path+".final-damage",12));fx.luckJackpot(center,radius,pulse,true);
                    spawnParticle(Particle.FIREWORK,center,90,radius*.5,1,radius*.5,.16);spawnParticle(Particle.TOTEM_OF_UNDYING,center,45,radius*.4,1,radius*.4,.12);playSound(center,Sound.ENTITY_GENERIC_EXPLODE,1.2f,1.3f);}
            }}.runTaskTimer(this,0L,5L);playSound(center,Sound.BLOCK_BEACON_ACTIVATE,1,1.5f);
        }
        case "rimebrand"->{Player t=rayTarget(p,28);if(t==null){refundCooldown(d,a);return;}rimebrandStacks.put(t.getUniqueId(),0);rimebrandCasters.put(t.getUniqueId(),p.getUniqueId());fx.rimebrand(t.getLocation(),0);t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,40,1,true,false,true));spawnParticle(Particle.SNOWFLAKE,t.getLocation().add(0,1,0),28,.45,.7,.45,.04);damage(p,t,getConfig().getDouble(path+".mark-damage",4.0));tell(p,"&bFrostbite mark applied!");}
        case "crystal-arsenal"->{Player t=rayTarget(p,32);if(t==null){refundCooldown(d,a);return;}UUID id=t.getUniqueId();int count=Math.max(1,Math.min(12,getConfig().getInt(path+".crystals",5)));Location o=p.getLocation().clone();new org.bukkit.scheduler.BukkitRunnable(){int n=0;public void run(){Player q=Bukkit.getPlayer(id);if(q==null||n>=count){cancel();return;}fx.crystalShot(o.clone().add(Math.cos(n*6.28/count),1.5,Math.sin(n*6.28/count)),q.getLocation());q.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,30,0,true,false,true));damage(p,q,getConfig().getDouble(path+".damage",5));n++;}}.runTaskTimer(this,0,5);}
        case "glacial-cataclysm"->{double r=Math.max(1.0,Math.min(10.0,finiteOr(getConfig().getDouble(path+".radius",6),6.0)));fx.glacialWarning(c,r);for(int i=0;i<7;i++){final int n=i;Bukkit.getScheduler().runTaskLater(this,()->{Location q=c.clone().add(Math.cos(n*6.28/7)*r*.65,0,Math.sin(n*6.28/7)*r*.65);fx.glacialImpact(q);spawnParticle(Particle.SNOWFLAKE,q,32,1.1,.7,1.1,.05);for(Player t:targetsAt(p,q,2)){t.setFreezeTicks(Math.max(t.getFreezeTicks(),60));t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,60,1,true,false,true));damage(p,t,getConfig().getDouble(path+".damage",12));}},10+n*3);}}
        case "stoneguard" -> {
            int duration = Math.max(1, Math.min(30, getConfig().getInt(path + ".duration", 8)));
            stoneguardUntil.put(p.getUniqueId(), System.currentTimeMillis() + duration * 1000L);
            for (Player target : targetsAt(p, p.getLocation(),
                    Math.max(1.0, Math.min(10.0, finiteOr(getConfig().getDouble(path + ".radius", 2.5), 2.5)))))
                damage(p, target, getConfig().getDouble(path + ".damage", 2.0));
            fx.stoneguard(p.getLocation());
        }
        case "faultline"->{Vector v=p.getLocation().getDirection().setY(0); if (!Double.isFinite(v.getX()) || !Double.isFinite(v.getZ()) || !Double.isFinite(v.lengthSquared()) || v.lengthSquared() < 1.0E-8) { double yaw=Math.toRadians(finiteOr(p.getLocation().getYaw(),0.0)); v=new Vector(-Math.sin(yaw),0,Math.cos(yaw)); } v.normalize(); Set<UUID> hit=new HashSet<>();int range=Math.max(1,Math.min(32,getConfig().getInt(path+".range",16)));for(int i=1;i<=range;i++){Location q=p.getLocation().clone().add(v.clone().multiply(i));if(!q.getBlock().isPassable())break;fx.faultline(q);for(Player t:targetsAt(p,q,1))if(hit.add(t.getUniqueId()))damage(p,t,getConfig().getDouble(path+".damage",10));}}
        case "titans-grasp"->{fx.titansGrasp(c);double radius=Math.max(1.0,Math.min(32.0,finiteOr(getConfig().getDouble(path+".radius",4),4.0)));for(Player t:targetsAt(p,c,radius))damage(p,t,getConfig().getDouble(path+".damage",18));}
        case "seed-of-ruin"->{int duration=Math.max(1,Math.min(20,getConfig().getInt(path+".duration",8)));double radius=Math.max(1.0,finiteOr(getConfig().getDouble(path+".radius",5),5.0));fx.seedBloom(c);new org.bukkit.scheduler.BukkitRunnable(){int n=0;public void run(){if(n++>=duration*2){cancel();return;}List<Player> ts=targetsAt(p,c,radius);if(!ts.isEmpty()){Player t=ts.get(0);fx.thornShot(c,t.getLocation());damage(p,t,getConfig().getDouble(path+".damage",3));}}}.runTaskTimer(this,0,10);}
        case "verdant-sanctuary" -> {
            int duration = Math.max(1, Math.min(30, getConfig().getInt(path + ".duration", 10)));
            double radius = Math.max(1.0, Math.min(32.0, finiteOr(getConfig().getDouble(path + ".radius", 6), 6.0)));
            for (Player target : targetsAt(p, c, radius))
                damage(p, target, getConfig().getDouble(path + ".damage", 2.0));
            fx.verdantSanctuary(c);
            new org.bukkit.scheduler.BukkitRunnable() {
                int ticks = 0;
                public void run() {
                    if (ticks++ >= duration || !p.isOnline() || !p.getWorld().equals(c.getWorld())) { cancel(); return; }
                    for (Player target : Bukkit.getOnlinePlayers())
                        if (target.getWorld().equals(c.getWorld())
                                && (target.equals(p) || trusted(p.getUniqueId(), target.getUniqueId()))
                                && target.getLocation().distanceSquared(c) <= radius * radius)
                            target.setHealth(Math.min(target.getMaxHealth(), target.getHealth()
                                    + Math.max(0.0, getConfig().getDouble(path + ".heal", 1.0))));
                    fx.verdantPulse(c);
                }
            }.runTaskTimer(this, 0, 20);
        }
        case "apex-bloom"->{int dur=Math.max(1,Math.min(20,getConfig().getInt(path+".duration",10)));double range=Math.max(1.0,finiteOr(getConfig().getDouble(path+".range",12),12.0));fx.apexBloom(c);new org.bukkit.scheduler.BukkitRunnable(){int n=0;public void run(){if(n++>=dur){cancel();return;}List<Player> ts=targetsAt(p,c,range);if(!ts.isEmpty()){Player t=ts.get(0);fx.thornShot(c,t.getLocation());damage(p,t,getConfig().getDouble(path+".damage",4));}}}.runTaskTimer(this,0,20);}
        case "revelation" -> {
            double radius = Math.max(1.0, Math.min(64.0, finiteOr(getConfig().getDouble(path + ".radius", 18), 18.0)));
            for (Player target : targets(p, radius)) {
                target.addPotionEffect(new org.bukkit.potion.PotionEffect(
                        org.bukkit.potion.PotionEffectType.GLOWING,
                        Math.max(1, Math.min(30, getConfig().getInt(path + ".duration", 5))) * 20, 0, true, false, false));
                target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS, 25, 0, true, false, true));
                damage(p, target, getConfig().getDouble(path + ".damage", 8.0));
            }
            fx.revelation(p.getLocation(), radius);
        }
        case "radiant-sanctuary" -> {
            int duration = Math.max(1, Math.min(30, getConfig().getInt(path + ".duration", 8)));
            Location center = p.getLocation().clone();
            for (Player target : targetsAt(p, center, 8.0)) {
                Location strike = target.getLocation().clone();
                spawnParticle(Particle.END_ROD, strike.clone().add(0,2,0), 24, .25,1.4,.25,.08);
                spawnParticle(Particle.FLASH, strike, 1);
                damage(p, target, getConfig().getDouble(path + ".damage", 12.0));
            }
            fx.radiantSanctuary(center);
            for (Player target : Bukkit.getOnlinePlayers())
                if (target.getWorld().equals(center.getWorld())
                        && (target.equals(p) || trusted(p.getUniqueId(), target.getUniqueId()))
                        && target.getLocation().distanceSquared(center) < 36.0)
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.RESISTANCE, duration * 20, 0, true, false, false));
        }
        case "divine-reversal" -> {
            double stored = Math.max(0.0, finiteOr(reversalStored.getOrDefault(p.getUniqueId(), 0.0), 0.0));
            reversalStored.put(p.getUniqueId(), 0.0);
            double shieldCap = Math.max(0.0, Math.min(20.0, finiteOr(getConfig().getDouble(path + ".shield-cap", 12.0), 12.0)));
            int amplifier = Math.max(0, (int) (Math.min(shieldCap, stored * 0.5) / 4.0) - 1);
            Location center = p.getLocation().clone();
            for (Player target : Bukkit.getOnlinePlayers())
                if (target.getWorld().equals(center.getWorld())
                        && (target.equals(p) || trusted(p.getUniqueId(), target.getUniqueId()))
                        && target.getLocation().distanceSquared(center) < 100.0)
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.ABSORPTION, 100, amplifier, true, false, false));
            double reflectedDamage = Math.max(8.0, Math.min(shieldCap, stored * 0.5));
            for (Player target : targetsAt(p, center, 10.0)) damage(p, target, reflectedDamage);
            spawnParticle(Particle.FIREWORK, center, 100, 4.5, 2.2, 4.5, .18);
            spawnParticle(Particle.END_ROD, center.clone().add(0,1,0), 70, 3.5, 1.6, 3.5, .12);
            spawnParticle(Particle.TOTEM_OF_UNDYING, center, 40, 2.5, 1.5, 2.5, .08);
            fx.divineReversal(center);
        }
        }
    }
    private void castVoid(Player p, String a, PlayerData d) {
        switch (a) {
            case "void-collapse" -> {
                String path = "settings.abilities.void.void-collapse";
                if (!ready(p, d, a, getConfig().getInt(path + ".cooldown", 8))) return;
                double damageAmount = finiteOr(getConfig().getDouble(path + ".damage", 16.0), 16.0);
                double knockback = Math.max(0.0, finiteOr(getConfig().getDouble(path + ".knockback", 0.9), 0.9));
                Player target = rayTarget(p, 40.0);
                if (target == null) {
                    tell(p, "&cLook directly at a player within 40 blocks to use Void Collapse.");
                    refundCooldown(d, a);
                    return;
                }
                Location center = target.getLocation().add(0, 1, 0);
                fx.voidCollapse(center);
                double splashRadius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 5.0), 5.0));
                for (Player nearby : targetsAt(p, target.getLocation(), splashRadius))
                    damage(p, nearby, damageAmount);
                Vector outward = target.getLocation().toVector().subtract(p.getLocation().toVector());
                if (outward.lengthSquared() > 0.0001) target.setVelocity(outward.normalize().multiply(knockback).setY(0.25));
                playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.65f);
                playSound(center, Sound.ENTITY_ENDERMAN_SCREAM, 0.8f, 0.7f);
            }
            case "void-step" -> {
                int cooldown = getConfig().getInt("settings.abilities.void.void-step.cooldown", 12);
                if (!ready(p, d, a, cooldown)) return;
                double distance = Math.max(1.0, finiteOr(
                        getConfig().getDouble("settings.abilities.void.void-step.distance", 10.0), 10.0));
                Location destination = safeDestination(p, distance);
                if (destination == null) {
                    tell(p, "&cNo clear teleport spot within " + (int) Math.ceil(distance) + " blocks.");
                    refundCooldown(d, a);
                    return;
                }
                Location old = p.getLocation().clone();
                fx.voidStepOut(old);
                if (!p.teleport(destination)) {
                    tell(p, "&cVoid Step was blocked.");
                    refundCooldown(d, a);
                    return;
                }
                fx.voidStepIn(destination);
                fx.voidStepTrail(old, destination);
                for (Player target : targetsAt(p, destination,
                        Math.max(1.0, getConfig().getDouble("settings.abilities.void.void-step.radius", 2.5))))
                    damage(p, target, getConfig().getDouble("settings.abilities.void.void-step.damage", 2.0));
                playSound(old, Sound.ENTITY_ENDERMAN_TELEPORT, 1, .8f);
                playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1.2f);
            }
            case "void-domain" -> {
                if (!ready(p, d, a, getConfig().getInt("settings.abilities.void.void-domain.cooldown", 90))) return;
                if (voidDomainActive) { refundCooldown(d, a); tell(p, "&cA Void Domain is already active."); return; }
                if (!createVoidDomain(p)) { refundCooldown(d, a); return; }
            }
            default -> tell(p, "&cUnknown Void ability.");
        }
    }

    private String domainBlockKey(org.bukkit.block.Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private boolean createVoidDomain(Player caster) {
        World world = caster.getWorld();
        Location blockOrigin = caster.getLocation().getBlock().getLocation();
        int configuredRadius = Math.max(4, Math.min(8, getConfig().getInt("settings.abilities.void.void-domain.radius", 7)));
        int configuredHeight = Math.max(5, Math.min(16, getConfig().getInt("settings.abilities.void.void-domain.height", 9)));
        // A true sphere must fit vertically as well as horizontally. The height setting
        // therefore caps the sphere's radius instead of stretching it into an ellipsoid.
        int radius = Math.max(2, Math.min(configuredRadius, (configuredHeight - 1) / 2));
        double centerX = blockOrigin.getBlockX() + 0.5;
        double centerY = blockOrigin.getBlockY() + 0.5;
        double centerZ = blockOrigin.getBlockZ() + 0.5;
        Location center = new Location(world, centerX, centerY, centerZ);
        int minX = blockOrigin.getBlockX() - radius, maxX = blockOrigin.getBlockX() + radius;
        int minY = blockOrigin.getBlockY() - radius, maxY = blockOrigin.getBlockY() + radius;
        int minZ = blockOrigin.getBlockZ() - radius, maxZ = blockOrigin.getBlockZ() + radius;
        if (minY < world.getMinHeight() || maxY >= world.getMaxHeight()
                || !world.getWorldBorder().isInside(new Location(world, minX, minY, minZ))
                || !world.getWorldBorder().isInside(new Location(world, maxX, maxY, maxZ))) {
            tell(caster, "&cThere is not enough room to create a Void Domain here.");
            return false;
        }
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    tell(caster, "&cLoad the nearby chunks before creating a Void Domain.");
                    return false;
                }
            }
        }

        voidDomainSealed = false;
        voidDomainWorld = world;
        voidDomainCenter = center;
        voidDomainRadius = radius;
        voidDomainMinX = minX; voidDomainMaxX = maxX;
        voidDomainMinY = minY; voidDomainMaxY = maxY;
        voidDomainMinZ = minZ; voidDomainMaxZ = maxZ;

        // Snapshot only the spherical shell. The inside remains open and walkable.
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!isVoidSphereShell(x, y, z, centerX, centerY, centerZ, radius)) continue;
                    org.bukkit.block.Block block = world.getBlockAt(x, y, z);
                    BlockState original = block.getState();
                    if (original instanceof org.bukkit.block.TileState) {
                        tell(caster, "&cVoid Domain cannot replace containers or tile-entity blocks.");
                        voidDomainOriginalBlocks.clear();
                        voidDomainProtectedBlocks.clear();
                        voidDomainWorld = null;
                        voidDomainCenter = null;
                        return false;
                    }
                    String key = domainBlockKey(block);
                    voidDomainOriginalBlocks.put(key, original);
                    voidDomainProtectedBlocks.add(key);
                }
            }
        }
        if (!writeVoidDomainRecovery()) {
            tell(caster, "&cVoid Domain could not save its block recovery data; no blocks were changed.");
            voidDomainOriginalBlocks.clear();
            voidDomainProtectedBlocks.clear();
            voidDomainWorld = null;
            voidDomainCenter = null;
            return false;
        }
        voidDomainActive = true;
        voidDomainCasterId = caster.getUniqueId();

        tell(caster, "&dVoid Domain forming! Escape before the sphere closes!");
        playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.0f, 0.55f);
        fx.domainStart(center, radius);

        final int[] layer = {0};
        final int diameter = radius * 2 + 1;
        voidDomainBuildTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!voidDomainActive || !caster.isOnline()) {
                if (voidDomainBuildTask != null) voidDomainBuildTask.cancel();
                voidDomainBuildTask = null;
                restoreVoidDomain();
                return;
            }
            if (layer[0] < diameter) {
                int y = minY + layer[0];
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        if (isVoidSphereShell(x, y, z, centerX, centerY, centerZ, radius))
                            world.getBlockAt(x, y, z).setType(Material.BLACK_CONCRETE, false);
                    }
                }
                fx.domainSphereLayer(world, centerX, centerY, centerZ, radius, y);
                layer[0]++;
                return;
            }

            voidDomainSealed = true;
            fx.domainSeal(center);
            if (voidDomainBuildTask != null) voidDomainBuildTask.cancel();
            voidDomainBuildTask = null;
            tell(caster, "&5Void Domain sealed! Enemies inside are trapped for 20 seconds.");
            for (Player target : world.getPlayers()) {
                Location at = target.getLocation();
                if (isInsideVoidDomain(at) && canVoidDomainTrap(target)) {
                    tell(target, "&5You are trapped inside the &dVoid Domain&5 for 20 seconds!");
                    damage(caster, target, getConfig().getDouble("settings.abilities.void.void-domain.damage", 2.0));
                }
            }
            voidDomainTask = Bukkit.getScheduler().runTaskLater(this, this::restoreVoidDomain, 20L * 20L);
        }, 0L, 2L);
        return true;
    }

    private boolean isVoidSphereShell(int x, int y, int z, double centerX, double centerY, double centerZ, int radius) {
        double dx = (x + 0.5) - centerX;
        double dy = (y + 0.5) - centerY;
        double dz = (z + 0.5) - centerZ;
        double distanceSquared = dx * dx + dy * dy + dz * dz;
        double outer = radius + 0.78;
        double inner = Math.max(0.0, radius - 0.78);
        return distanceSquared <= outer * outer && distanceSquared >= inner * inner;
    }

    private boolean canVoidDomainTrap(Player player) {
        if (player == null || voidDomainCasterId == null || player.getGameMode() == GameMode.CREATIVE
                || player.getGameMode() == GameMode.SPECTATOR || player.getUniqueId().equals(voidDomainCasterId))
            return false;
        return !trusted(voidDomainCasterId, player.getUniqueId());
    }

    private boolean isInsideVoidDomain(Location location) {
        if (location == null || voidDomainWorld == null || voidDomainCenter == null
                || !voidDomainWorld.equals(location.getWorld())) return false;
        return location.distanceSquared(voidDomainCenter) < Math.pow(Math.max(0.5, voidDomainRadius - 0.25), 2);
    }

    private void restoreVoidDomain() {
        if (voidDomainTask != null) { voidDomainTask.cancel(); voidDomainTask = null; }
        if (voidDomainBuildTask != null) { voidDomainBuildTask.cancel(); voidDomainBuildTask = null; }
        boolean hadSnapshot = !voidDomainOriginalBlocks.isEmpty();
        boolean wasActive = voidDomainActive;
        boolean restored = true;
        for (BlockState original : voidDomainOriginalBlocks.values()) {
            World world = original.getWorld();
            if (world != null && !world.isChunkLoaded(original.getX() >> 4, original.getZ() >> 4))
                world.getChunkAt(original.getX() >> 4, original.getZ() >> 4);
            if (!original.update(true, false)) restored = false;
        }
        voidDomainOriginalBlocks.clear();
        voidDomainProtectedBlocks.clear();
        if ((hadSnapshot || wasActive) && restored && voidDomainFile != null
                && voidDomainFile.exists() && !voidDomainFile.delete())
            getLogger().warning("Void Domain blocks were restored, but the recovery file could not be deleted.");
        else if (!restored)
            getLogger().severe("Some Void Domain blocks could not be restored; the recovery file was kept for the next startup.");
        voidDomainActive = false;
        voidDomainSealed = false;
        voidDomainWorld = null;
        voidDomainCenter = null;
        voidDomainRadius = 0;
        voidDomainCasterId = null;
        if (wasActive) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                fx.voidDissipate(player.getLocation().add(0, 1, 0));
            }
        }
    }

    @EventHandler
    public void onVoidDomainBlockBreak(BlockBreakEvent event) {
        if (voidDomainProtectedBlocks.contains(domainBlockKey(event.getBlock()))) event.setCancelled(true);
    }

    @EventHandler
    public void onVoidDomainTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        if (!voidDomainActive || !voidDomainSealed || event.getTo() == null
                || !canVoidDomainTrap(event.getPlayer())) return;
        if (isInsideVoidDomain(event.getFrom()) && !isInsideVoidDomain(event.getTo())) {
            event.setCancelled(true);
            tell(event.getPlayer(), "&cThe sealed Void Domain prevents you from escaping.");
        }
    }

    @EventHandler
    public void onVoidDomainMove(org.bukkit.event.player.PlayerMoveEvent event) {
        if (!voidDomainActive || !voidDomainSealed || !canVoidDomainTrap(event.getPlayer())
                || !isInsideVoidDomain(event.getFrom()) || event.getTo() == null) return;
        if (!isInsideVoidDomain(event.getTo())) {
            event.setTo(event.getFrom());
            event.getPlayer().setVelocity(new Vector(0, 0, 0));
        }
    }

    @EventHandler
    public void onVoidDomainEntityExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> voidDomainProtectedBlocks.contains(domainBlockKey(block)));
    }

    @EventHandler
    public void onVoidDomainBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> voidDomainProtectedBlocks.contains(domainBlockKey(block)));
    }

    private boolean isHazardousMovementBlock(Material material) {
        return switch (material) {
            case LAVA, FIRE, SOUL_FIRE, CACTUS, MAGMA_BLOCK, POWDER_SNOW,
                    SWEET_BERRY_BUSH, WITHER_ROSE, CAMPFIRE, SOUL_CAMPFIRE -> true;
            default -> false;
        };
    }

    private boolean isSafePlayerSpace(World world, Location feet) {
        if (world == null || feet == null || feet.getWorld() == null || !world.equals(feet.getWorld())) return false;
        double[][] offsets = {{0,0},{0.30,0},{-0.30,0},{0,0.30},{0,-0.30}};
        for (double[] offset : offsets) {
            for (double y : new double[]{0.0, 1.0, 1.8}) {
                Location sample = feet.clone().add(offset[0], y, offset[1]);
                if (!world.isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4)
                        || !world.getWorldBorder().isInside(sample)
                        || !sample.getBlock().isPassable()
                        || isHazardousMovementBlock(sample.getBlock().getType())) return false;
            }
        }
        return true;
    }

    private Location safeDestination(Player player, double distance) {
        distance = Math.max(1.0, finiteOr(distance, 10.0));
        Location start = player.getLocation();
        Vector direction = start.getDirection().setY(0);
        if (!Double.isFinite(direction.getX()) || !Double.isFinite(direction.getZ()) || direction.lengthSquared() < 1.0E-8) {
            double yaw = Math.toRadians(finiteOr(start.getYaw(), 0.0));
            direction = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        if (!Double.isFinite(direction.lengthSquared()) || direction.lengthSquared() < 1.0E-8) return null;
        direction.normalize();
        for (double travelled = Math.max(1.0, distance); travelled >= 1.0; travelled -= 0.5) {
            Location destination = start.clone().add(direction.clone().multiply(travelled));
            destination.setYaw(start.getYaw());
            destination.setPitch(start.getPitch());
            if (!isSafePlayerSpace(start.getWorld(), destination)) continue;
            Material feet = destination.getBlock().getType();
            Material head = destination.clone().add(0, 1, 0).getBlock().getType();
            boolean safeMaterial = feet != Material.LAVA && feet != Material.FIRE && feet != Material.SOUL_FIRE
                    && feet != Material.CACTUS && feet != Material.MAGMA_BLOCK && feet != Material.POWDER_SNOW
                    && head != Material.LAVA && head != Material.FIRE && head != Material.SOUL_FIRE;
            if (safeMaterial) return destination;
        }
        return null;
    }

    private boolean performDash(Player player, double distance, double hitDamage, boolean overcharged) {
        // Dash along the full direction the player is looking; no block target is required.
        Location start = player.getLocation();
        // Follow the camera direction directly; no block/entity target is required.
        Vector direction = safeLookDirection(player);
        World world = player.getWorld();
        if (!isSafePlayerSpace(world, start.clone().add(direction.clone().multiply(1.15)))) {
            tell(player, "&cThere is no safe space to dash into.");
            return false;
        }
        Set<UUID> hit = new HashSet<>();
        final Vector dashDirection = direction.clone();
        final double dashSpeed = overcharged ? 1.9 : 1.7;
        final int dashTicks = Math.max(1, (int) Math.ceil(distance / dashSpeed));
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world) || ticks++ >= dashTicks) {
                    cancel();
                    return;
                }
                Location current = player.getLocation();
                Location ahead = current.clone().add(dashDirection.clone().multiply(1.15));
                Location aheadHead = ahead.clone().add(0, 1, 0);
                if (!isSafePlayerSpace(world, ahead)) {
                    Vector velocity = player.getVelocity();
                    player.setVelocity(new Vector(0, finiteOr(velocity.getY(), 0.0), 0));
                    cancel();
                    return;
                }
                player.setVelocity(dashDirection.clone().multiply(dashSpeed));
                fx.dashTrail(current, overcharged);
                for (Entity entity : player.getNearbyEntities(1.4, 1.4, 1.4)) {
                    if (entity instanceof Player target && !target.equals(player)
                            && hit.add(target.getUniqueId())
                            && !trusted(player.getUniqueId(), target.getUniqueId())) {
                        damage(player, target, hitDamage);
                    }
                }
            }
        }.runTaskTimer(this, 0L, 1L);
        playSound(start, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .65f, overcharged ? .8f : 1.3f);
        fx.dashStart(start, overcharged);
        return true;
    }

    private void refreshAirFlight(Player player) {
        UUID id = player.getUniqueId();
        boolean air = profile(id).anomaly.equals("AIR");
        if (!air || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            airDoubleJumpCooldowns.remove(id);
            if (player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
                player.setFlying(false);
                player.setAllowFlight(false);
            }
            return;
        }
        boolean ready = player.isOnGround() || System.currentTimeMillis() >= airDoubleJumpCooldowns.getOrDefault(id, 0L);
        if (!player.isFlying()) player.setAllowFlight(ready);
    }

    @EventHandler public void onAirDoubleJump(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!profile(id).anomaly.equals("AIR")
                || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return;
        event.setCancelled(true);
        player.setFlying(false);
        long now = System.currentTimeMillis();
        long readyAt = airDoubleJumpCooldowns.getOrDefault(id, 0L);
        if (now < readyAt) {
            player.setAllowFlight(false);
            return;
        }
        long cooldown = Math.max(0L, getConfig().getLong("settings.air.double-jump-cooldown-seconds", 2L)) * 1000L;
        airDoubleJumpCooldowns.put(id, now + cooldown);
        player.setAllowFlight(false);
        Vector forward = player.getLocation().getDirection().setY(0);
        if (!Double.isFinite(forward.getX()) || !Double.isFinite(forward.getZ())
                || !Double.isFinite(forward.lengthSquared()) || forward.lengthSquared() < 0.0001) {
            forward = player.getVelocity().setY(0);
        }
        if (!Double.isFinite(forward.getX()) || !Double.isFinite(forward.getZ())
                || !Double.isFinite(forward.lengthSquared()) || forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize().multiply(finiteOr(getConfig().getDouble("settings.air.double-jump-forward-boost", 1.05), 1.05));
        Vector velocity = player.getVelocity();
        velocity.setX(forward.getX());
        velocity.setZ(forward.getZ());
        velocity.setY(finiteOr(getConfig().getDouble("settings.air.double-jump-vertical-boost", 0.68), 0.68));
        player.setVelocity(velocity);
        Location at = player.getLocation();
        fx.airJump(at);
        playSound(at, Sound.ENTITY_PHANTOM_FLAP, .8f, 1.35f);
    }

    @EventHandler public void onAirMove(PlayerMoveEvent event) {
        if (event.getTo() == null || !profile(event.getPlayer().getUniqueId()).anomaly.equals("AIR")) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return;
        if (player.isOnGround()) {
            if (!player.isFlying()) player.setAllowFlight(true);
        } else if (!player.isFlying() && System.currentTimeMillis() < airDoubleJumpCooldowns.getOrDefault(player.getUniqueId(), 0L)) {
            player.setAllowFlight(false);
        }
    }


    private void castPyro(Player player, String ability, PlayerData data) {
        switch (ability) {
            case "flame-burst" -> {
                String path = "settings.abilities.pyro.flame-burst";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 8))) return;
                double range = Math.max(4.0, finiteOr(getConfig().getDouble(path + ".range", 28.0), 28.0));
                double amount = finiteOr(getConfig().getDouble(path + ".damage", 12.0), 12.0);
                int fireTicks = Math.max(0, getConfig().getInt(path + ".fire-ticks", 60));
                Location start = player.getEyeLocation();
                Player hitTarget = rayTarget(player, range);
                Location end;
                if (hitTarget != null) {
                    Player target = hitTarget;
                    end = target.getLocation().add(0, 1, 0);
                    if (data.stage >= 2) amount *= Math.max(1.0, finiteOr(getConfig().getDouble("settings.pyro.stage-2-damage-multiplier", 1.20), 1.20));
                    damage(player, target, amount);
                    target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
                } else {
                    org.bukkit.block.Block block = player.getTargetBlockExact((int) range);
                    end = block == null ? start.clone().add(safeLookDirection(player).multiply(range)) : block.getLocation().add(0.5, 0.5, 0.5);
                }
                fx.pyroFlameBurst(start, end);
                playSound(end, Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.8f);
                tell(player, "&cFlame Burst unleashed!");
            }
            case "magma-eruption" -> {
                String path = "settings.abilities.pyro.magma-eruption";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 18))) return;
                double range = Math.max(4.0, Math.min(64.0, finiteOr(getConfig().getDouble(path + ".range", 24.0), 24.0)));
                org.bukkit.block.Block block = player.getTargetBlockExact((int) range);
                Location center = block == null ? player.getLocation().clone().add(safeLookDirection(player).multiply(range)) : block.getLocation().add(0.5, 0.0, 0.5);
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 5.0), 5.0));
                double amount = finiteOr(getConfig().getDouble(path + ".damage", 18.0), 18.0);
                int fireTicks = Math.max(0, Math.min(1200, getConfig().getInt(path + ".fire-ticks", 80)));
                if (data.stage >= 2) amount *= Math.max(1.0, finiteOr(getConfig().getDouble("settings.pyro.stage-2-damage-multiplier", 1.20), 1.20));
                for (Player target : targetsAt(player, center, radius)) {
                    damage(player, target, amount); target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
                }
                fx.pyroMagmaEruption(center, radius);
                playSound(center, Sound.BLOCK_LAVA_POP, 1.2f, 0.65f);
                playSound(center, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 0.7f);
                tell(player, "&6Magma Eruption!");
            }
            case "meteor-crash" -> {
                String path = "settings.abilities.pyro.meteor-crash";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 40))) return;
                double range = Math.max(4.0, Math.min(64.0, finiteOr(getConfig().getDouble(path + ".range", 32.0), 32.0)));
                org.bukkit.block.Block block = player.getTargetBlockExact((int) range);
                Location center = block == null ? player.getLocation().clone().add(safeLookDirection(player).multiply(range)) : block.getLocation().add(0.5, 0.0, 0.5);
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 6.0), 6.0));
                double amount = finiteOr(getConfig().getDouble(path + ".damage", 28.0), 28.0);
                double knockback = Math.max(0.0, Math.min(4.0, finiteOr(getConfig().getDouble(path + ".knockback", 1.0), 1.0)));
                int fireTicks = Math.max(0, Math.min(1200, getConfig().getInt(path + ".fire-ticks", 100)));
                if (data.stage >= 2) amount *= Math.max(1.0, finiteOr(getConfig().getDouble("settings.pyro.stage-2-damage-multiplier", 1.20), 1.20));
                for (Player target : targetsAt(player, center, radius)) {
                    damage(player, target, amount); target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
                    Vector away = target.getLocation().toVector().subtract(center.toVector());
                    if (away.lengthSquared() > 0.0001) target.setVelocity(away.normalize().multiply(knockback).setY(0.35));
                }
                fx.pyroMeteorCrash(center, radius);
                playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 0.65f);
                tell(player, "&6Meteor Crash!");
            }
            default -> tell(player, "&cUnknown Pyro ability.");
        }
    }

    private void castAir(Player player, String ability, PlayerData data) {
        switch (ability) {
            case "air-dash" -> {
                String path = "settings.abilities.air.air-dash";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 8))) return;
                if (!performAirDash(player)) refundCooldown(data, ability);
            }
            case "gale-burst" -> {
                String path = "settings.abilities.air.gale-burst";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 18))) return;
                Location center = player.getLocation().add(0, 1, 0);
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 6.0), 6.0));
                double damageAmount = finiteOr(getConfig().getDouble(path + ".damage", 18.0), 18.0);
                double push = Math.max(0.0, finiteOr(getConfig().getDouble(path + ".knockback", 1.15), 1.15));
                for (Player target : targetsAt(player, center, radius)) {
                    damage(player, target, damageAmount);
                    Vector away = target.getLocation().toVector().subtract(player.getLocation().toVector());
                    if (away.lengthSquared() > 0.0001) target.setVelocity(away.normalize().multiply(push).setY(0.42));
                }
                fx.galeBurst(center, radius);
                playSound(center, Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.75f);
                playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
                tell(player, "&bGale Burst unleashed!");
            }
            case "tempest-slam" -> {
                String path = "settings.abilities.air.tempest-slam";
                if (!ready(player, data, ability, getConfig().getInt(path + ".cooldown", 35))) return;
                performTempestSlam(player, path);
            }
            default -> tell(player, "&cUnknown Air ability.");
        }
    }

    private void performTempestSlam(Player player, String path) {
        World world = player.getWorld();
        boolean launched = !player.isOnGround();
        if (launched) {
            player.setVelocity(new Vector(0, -1.8, 0));
        } else {
            player.setVelocity(new Vector(0, Math.max(0.65, finiteOr(getConfig().getDouble(path + ".launch-height", 2.65), 2.65)), 0));
        }
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;
            boolean diving = launched;
            @Override public void run() {
                if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world) || ticks++ > 50) {
                    cancel();
                    return;
                }
                if (!diving && ticks >= 6) {
                    diving = true;
                    player.setVelocity(new Vector(0, -1.8, 0));
                }
                if (diving) {
                    player.setVelocity(new Vector(0, -1.8, 0));
                    Location below = player.getLocation().clone().subtract(0, 0.15, 0);
                    if (player.isOnGround() || !below.getBlock().isPassable()) {
                        impact();
                        cancel();
                        return;
                    }
                    Location trail = player.getLocation().add(0, 0.25, 0);
                    fx.tempestTrail(trail, ticks);
                }
            }
            private void impact() {
                Location center = player.getLocation().clone();
                center.setY(Math.floor(center.getY()) + 0.25);
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 5.0), 5.0));
                double damageAmount = finiteOr(getConfig().getDouble(path + ".damage", 30.0), 30.0);
                double knockback = Math.max(0.0, finiteOr(getConfig().getDouble(path + ".knockback", 1.25), 1.25));
                for (Player target : targetsAt(player, center, radius)) {
                    damage(player, target, damageAmount);
                    Vector away = target.getLocation().toVector().subtract(center.toVector());
                    if (away.lengthSquared() > 0.0001) target.setVelocity(away.normalize().multiply(knockback).setY(0.55));
                }
                fx.tempestImpact(player, center, radius);
                playSound(center, Sound.ENTITY_PHANTOM_FLAP, 1.4f, 0.55f);
                playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.65f);
                tell(player, "&bTempest Slam!");
            }
        }.runTaskTimer(this, 0L, 1L);
        fx.tempestLaunch(player.getLocation());
        playSound(player.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1.1f, 1.5f);
    }

    private boolean performAirDash(Player player) {
        Location start = player.getLocation();
        // Air Dash follows the camera direction and works while looking into open air.
        Vector direction = safeLookDirection(player);
        World world = player.getWorld();
        if (!isSafePlayerSpace(world, start.clone().add(direction.clone().multiply(1.0)))) {
            tell(player, "&cThere is no safe space to Air Dash into.");
            return false;
        }
        double speed = Math.max(0.5,
                finiteOr(getConfig().getDouble("settings.abilities.air.air-dash.speed", 1.55), 1.55));
        int duration = Math.max(1, getConfig().getInt("settings.abilities.air.air-dash.ticks", 6));
        Set<UUID> hitTargets = new HashSet<>();
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world) || ticks++ >= duration) {
                    cancel();
                    return;
                }
                Location current = player.getLocation();
                Location ahead = current.clone().add(direction.clone().multiply(1.0));
                if (!isSafePlayerSpace(world, ahead)) {
                    Vector velocity = player.getVelocity();
                    player.setVelocity(new Vector(0, finiteOr(velocity.getY(), 0.0), 0));
                    cancel();
                    return;
                }
                player.setVelocity(direction.clone().multiply(speed));
                for (Player target : targetsAt(player, current, 1.5))
                    if (hitTargets.add(target.getUniqueId()))
                        damage(player, target, getConfig().getDouble("settings.abilities.air.air-dash.damage", 4.0));
                fx.airDashTrail(current, ticks);
            }
        }.runTaskTimer(this, 0L, 1L);
        playSound(start, Sound.ENTITY_PHANTOM_FLAP, .9f, 1.7f);
        fx.airDashStart(start);
        return true;
    }

    private void drawCustomLightning(Location origin, Location target) {
        if (origin.getWorld() == null || !origin.getWorld().equals(target.getWorld())
                || !getConfig().getBoolean("settings.effects.particles-enabled", true)) return;
        World world = origin.getWorld();
        Vector start = origin.toVector();
        Vector end = target.toVector();
        Vector direction = end.clone().subtract(start);
        double length = direction.length();
        if (!Double.isFinite(length) || length < 0.1) return;
        Vector forward = direction.clone().normalize();
        Vector reference = Math.abs(forward.getY()) < 0.9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
        Vector side = forward.clone().crossProduct(reference).normalize();
        Vector other = forward.clone().crossProduct(side).normalize();
        Particle.DustOptions electricBlue = new Particle.DustOptions(Color.fromRGB(75, 175, 255), 1.15f);
        Particle.DustOptions electricWhite = new Particle.DustOptions(Color.fromRGB(225, 245, 255), 0.85f);
        Random random = new Random();
        double density = getConfig().getDouble("settings.effects.particle-density", 1.0);
        if (!Double.isFinite(density)) density = 1.0;
        density = Math.max(0.0, Math.min(1.0, density));
        if (density <= 0.0) return;
        int segments = Math.max(1, Math.min(15, (int) Math.round(
                Math.max(8, Math.min(10, (int) Math.ceil(length * 0.5))) * density)));
        for (int i = 1; i <= segments; i++) {
            double progress = (double) i / segments;
            Vector point = start.clone().add(direction.clone().multiply(progress));
            if (i < segments) {
                double taper = Math.sin(Math.PI * progress);
                point.add(side.clone().multiply((random.nextDouble() - 0.5) * 1.15 * taper));
                point.add(other.clone().multiply((random.nextDouble() - 0.5) * 1.15 * taper));
            }
            Location particleAt=point.toLocation(world);
            world.spawnParticle(Particle.DUST,particleAt,1,0,0,0,0,electricBlue);
            if(i%2==0) world.spawnParticle(Particle.ELECTRIC_SPARK,particleAt,1,.025,.025,.025,.01);
            if(i%3==0) world.spawnParticle(Particle.DUST,particleAt,1,0,0,0,0,electricWhite);
        }
        world.spawnParticle(Particle.FLASH, target, 1);
        world.spawnParticle(Particle.ELECTRIC_SPARK, target, 20, .35, .55, .35, .12);
        playSound(target, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 1.15f);
    }

    private void castVoltage(Player p,String a,PlayerData d) {
        switch(a) {
            case "lightning-strike", "lightning-strike-plus" -> {
                String path = "settings.abilities.voltage."
                        + (a.equals("lightning-strike-plus") ? "lightning-strike-plus" : "lightning-strike");
                int cooldown = Math.max(1, getConfig().getInt(path + ".cooldown", 10));
                int maxShots = Math.max(1, Math.min(3, d.stage));
                long now = System.currentTimeMillis();
                long reloadUntil = d.abilityCooldowns.getOrDefault("lightning-strike", 0L);
                if (reloadUntil > now) {
                    tell(p, "&cLightning recharging: " + ((reloadUntil - now + 999L) / 1000L) + "s.");
                    return;
                }
                if (reloadUntil > 0L) {
                    d.abilityCooldowns.remove("lightning-strike");
                    d.lightningShotsUsed = 0;
                }
                if (d.lightningShotsUsed >= maxShots) d.lightningShotsUsed = 0;
                double range = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".range", 24.0), 24.0));
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble(path + ".radius", 3.5), 3.5));
                double configuredDamage = Math.max(0.0, finiteOr(getConfig().getDouble(path + ".damage", 24.0), 24.0));
                Player aimedPlayer = rayTarget(p, range);
                Block aimedBlock = p.getTargetBlockExact((int) Math.ceil(range));
                Location hit = aimedPlayer != null
                        ? aimedPlayer.getLocation().clone().add(0.0, 0.15, 0.0)
                        : aimedBlock != null
                            ? aimedBlock.getLocation().add(0.5, 1.0, 0.5)
                            : p.getEyeLocation().clone().add(safeLookDirection(p).multiply(range));
                if (hit.getWorld() == null || !hit.getWorld().equals(p.getWorld())) {
                    tell(p, "&cYour lightning strike has no valid target.");
                    return;
                }
                if (!beginAbilityLockout(p, d, now)) return;
                d.lightningShotsUsed++;
                int shotsLeft = maxShots - d.lightningShotsUsed;
                if (shotsLeft == 0) d.abilityCooldowns.put("lightning-strike", now + cooldown * 1000L);
                saveAll();
                Location boltTop = hit.clone().add(0.0, 18.0, 0.0);
                drawCustomLightning(boltTop, hit);
                fx.strikeImpact(hit, radius);
                hit.getWorld().strikeLightningEffect(hit);
                for (Player target : targetsAt(p, hit, radius)) {
                    // Keep the hit above one heart against a full Protection IV diamond set.
                    damage(p, target, Math.max(configuredDamage, 18.0));
                }
                playSound(hit, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 1.05f);
                tell(p, "&bLightning Strike &7— &f" + shotsLeft + "/" + maxShots + " shots remaining.");
            }
            case "flash-dash", "thunder-dash" -> {
                String path = "settings.abilities.voltage." + a;
                int cooldown = Math.max(1, getConfig().getInt(path + ".cooldown", a.equals("flash-dash") ? 14 : 22));
                if (!ready(p, d, a, cooldown)) return;
                double defaultDistance = 10.0;
                double distance = Math.max(1.0,
                        finiteOr(getConfig().getDouble(path + ".distance", defaultDistance), defaultDistance));
                double hitDamage = finiteOr(getConfig().getDouble(path + ".damage", a.equals("flash-dash") ? 12.0 : 16.0),
                        a.equals("flash-dash") ? 12.0 : 16.0);
                if (!performDash(p, distance, hitDamage, a.equals("thunder-dash"))) refundCooldown(d, a);
            }
            case "thunderstorm" -> {if(!ready(p,d,a,getConfig().getInt("settings.abilities.voltage.thunderstorm.cooldown",25)))return;
                Block aimedBlock = p.getTargetBlockExact(24);
                Location center = aimedBlock == null
                        ? p.getLocation().clone().add(safeLookDirection(p).multiply(8.0))
                        : aimedBlock.getLocation();
                int count = Math.max(1, getConfig().getInt("settings.abilities.voltage.thunderstorm.strikes", 5));
                double r = Math.max(1.0, finiteOr(getConfig().getDouble("settings.abilities.voltage.thunderstorm.radius", 6.0), 6.0));
                double dmg = finiteOr(getConfig().getDouble("settings.abilities.voltage.thunderstorm.damage", 14.0), 14.0);
                fx.thunderstormCloud(center,r);
                for(int i=0;i<count;i++){Location at=center.clone().add((Math.random()-.5)*r*2,0,(Math.random()-.5)*r*2);p.getWorld().strikeLightningEffect(at);fx.strikeImpact(at,2.5);}
                for (Player target : targetsAt(p, center, r)) damage(p, target, dmg);
                playSound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1, 1);}
            case "godstrike" -> {
                double radius = Math.max(1.0, finiteOr(getConfig().getDouble("settings.abilities.voltage.godstrike.radius", 10.0), 10.0));
                int strikes = Math.max(1, Math.min(100, getConfig().getInt("settings.abilities.voltage.godstrike.strikes", 30)));
                double strikeDamage = Math.max(0.0, finiteOr(getConfig().getDouble("settings.abilities.voltage.godstrike.damage", 28.0), 28.0));
                if (!ready(p, d, a, getConfig().getInt("settings.abilities.voltage.godstrike.cooldown", 90))) return;
                Location center = p.getLocation().clone();
                tell(p, "&eGodstrike unleashed! Lightning barrage incoming.");
                playSound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1, 1);
                fx.godstrikeCharge(center, radius);

                new org.bukkit.scheduler.BukkitRunnable() {
                    int remaining = strikes;
                    @Override public void run() {
                        if (!p.isOnline() || remaining-- <= 0 || !center.getWorld().equals(p.getWorld())) {
                            cancel();
                            return;
                        }
                        Location casterLocation = p.getLocation();
                        double radiusSquared = radius * radius;
                        List<Player> targets = center.getWorld().getPlayers().stream()
                                .filter(target -> canAbilityTarget(p, target)
                                        && target.getLocation().distanceSquared(casterLocation) <= radiusSquared)
                                .toList();
                        Location strikeAt;
                        if (!targets.isEmpty()) {
                            Player target = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));
                            strikeAt = target.getLocation().clone();
                            center.getWorld().strikeLightningEffect(strikeAt);
                            if (strikeDamage > 0) damage(p, target, strikeDamage);
                        } else {
                            Location currentCenter = p.getLocation();
                            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2.0);
                            double distance = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * radius;
                            int x = currentCenter.getBlockX() + (int) Math.round(Math.cos(angle) * distance);
                            int z = currentCenter.getBlockZ() + (int) Math.round(Math.sin(angle) * distance);
                            strikeAt = currentCenter.getWorld().getHighestBlockAt(x, z).getLocation().add(0.5, 1, 0.5);
                            currentCenter.getWorld().strikeLightningEffect(strikeAt);
                        }
                        fx.strikeImpactLite(strikeAt);
                        if (remaining <= 0) cancel();
                    }
                }.runTaskTimer(this, 0L, 2L);
            }
            default -> tell(p,"&cUnknown Voltage ability.");
        }
    }

    private void loadData() {
        if(!dataFile.exists())return;YamlConfiguration y=YamlConfiguration.loadConfiguration(dataFile);
        for(String key:y.getKeys(false))try{UUID id=UUID.fromString(key);PlayerData d=new PlayerData();String path=key+".";
            d.anomaly=Objects.toString(y.getString(path+"anomaly",""),"");d.stage=Math.max(1,Math.min(3,y.getInt(path+"stage",1)));d.kills=Math.max(0,y.getInt(path+"kills",0));d.deaths=Math.max(0,y.getInt(path+"deaths",0));d.pendingReroll=y.getBoolean(path+"pending-reroll",false);d.lastRequest=Math.max(0L,y.getLong(path+"last-request",0L));d.lightningShotsUsed=Math.max(0,y.getInt(path+"lightning-shots-used",0));d.maceCooldownUntil=Math.max(0L,y.getLong(path+"mace-cooldown-until",0L));
            ConfigurationSection cds=y.getConfigurationSection(path+"cooldowns");if(cds!=null)for(String s:cds.getKeys(false)){long until=cds.getLong(s,0L);if(until>0L)d.abilityCooldowns.put(s,until);}
            ConfigurationSection slots=y.getConfigurationSection(path+"ability-slots");if(slots!=null)for(String slot:slots.getKeys(false))try{int n=Integer.parseInt(slot);String ability=slots.getString(slot);if(n>=1&&n<=3&&ability!=null&&abilityAllowed(d.anomaly,ability))d.abilitySlots.put(n,ability);}catch(NumberFormatException ignored){}
            data.put(id,d);}catch(IllegalArgumentException ignored){}
    }
    private boolean writeYamlAtomically(File target, YamlConfiguration yaml, java.util.logging.Logger logger, String label) {
        File folder = target.getParentFile();
        File temporary = null;
        try {
            if (folder != null) java.nio.file.Files.createDirectories(folder.toPath());
            temporary = File.createTempFile(target.getName(), ".tmp", folder);
            java.nio.file.Files.writeString(temporary.toPath(), yaml.saveToString(), java.nio.charset.StandardCharsets.UTF_8);
            try {
                java.nio.file.Files.move(temporary.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                java.nio.file.Files.move(temporary.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException ex) {
            logger.severe("Could not save " + label + ": " + ex.getMessage());
            return false;
        } finally {
            if (temporary != null && temporary.exists() && !temporary.delete())
                logger.warning("Could not remove temporary " + label + " file " + temporary.getName());
        }
    }

    private boolean writeVoidDomainRecovery() {
        if (voidDomainFile == null || voidDomainOriginalBlocks.isEmpty()) return false;
        YamlConfiguration snapshot = new YamlConfiguration();
        int index = 0;
        for (BlockState state : voidDomainOriginalBlocks.values()) {
            Block block = state.getBlock();
            String path = "blocks." + index++;
            snapshot.set(path + ".world", block.getWorld().getUID().toString());
            snapshot.set(path + ".x", block.getX());
            snapshot.set(path + ".y", block.getY());
            snapshot.set(path + ".z", block.getZ());
            snapshot.set(path + ".data", state.getBlockData().getAsString());
        }
        return writeYamlAtomically(voidDomainFile, snapshot, getLogger(), "Void Domain recovery data");
    }

    private void restorePersistedVoidDomain() {
        if (voidDomainFile == null || !voidDomainFile.isFile()) return;
        YamlConfiguration recovery = YamlConfiguration.loadConfiguration(voidDomainFile);
        ConfigurationSection blocks = recovery.getConfigurationSection("blocks");
        if (blocks == null || blocks.getKeys(false).isEmpty()) {
            getLogger().severe("Void Domain recovery file is empty or malformed; leaving it in place for manual recovery.");
            return;
        }
        List<DomainRecoveryBlock> restore = new ArrayList<>();
        try {
            for (String key : blocks.getKeys(false)) {
                String worldText = blocks.getString(key + ".world");
                String dataText = blocks.getString(key + ".data");
                if (worldText == null || dataText == null || dataText.isBlank())
                    throw new IllegalArgumentException("Missing world or block data for entry " + key);
                World world = Bukkit.getWorld(UUID.fromString(worldText));
                if (world == null) throw new IllegalStateException("World " + worldText + " is not loaded.");
                int x = blocks.getInt(key + ".x");
                int y = blocks.getInt(key + ".y");
                int z = blocks.getInt(key + ".z");
                restore.add(new DomainRecoveryBlock(world, x, y, z, Bukkit.createBlockData(dataText)));
            }
        } catch (RuntimeException ex) {
            getLogger().severe("Could not read Void Domain recovery data; no blocks were changed: " + ex.getMessage());
            return;
        }
        for (DomainRecoveryBlock block : restore) {
            if (!block.world().isChunkLoaded(block.x() >> 4, block.z() >> 4))
                block.world().getChunkAt(block.x() >> 4, block.z() >> 4);
        }
        for (DomainRecoveryBlock block : restore)
            block.world().getBlockAt(block.x(), block.y(), block.z()).setBlockData(block.data(), false);
        if (!voidDomainFile.delete())
            getLogger().warning("Void Domain blocks were restored, but the recovery file could not be deleted.");
        else getLogger().info("Recovered and restored " + restore.size() + " Void Domain blocks from the previous session.");
    }

    private void saveAll() {
        if (dataFile == null) return;
        YamlConfiguration snapshot = new YamlConfiguration();
        for (var entry : data.entrySet()) {
            String path = entry.getKey().toString(); PlayerData d = entry.getValue();
            snapshot.set(path + ".anomaly", d.anomaly); snapshot.set(path + ".stage", d.stage);
            snapshot.set(path + ".kills", d.kills); snapshot.set(path + ".deaths", d.deaths);
            snapshot.set(path + ".pending-reroll", d.pendingReroll); snapshot.set(path + ".last-request", d.lastRequest); snapshot.set(path + ".lightning-shots-used", d.lightningShotsUsed); if (d.maceCooldownUntil > 0L) snapshot.set(path + ".mace-cooldown-until", d.maceCooldownUntil);
            for (var cooldown : d.abilityCooldowns.entrySet()) if (cooldown.getValue() > 0L) snapshot.set(path + ".cooldowns." + cooldown.getKey(), cooldown.getValue());
            for (var ability : d.abilitySlots.entrySet()) snapshot.set(path + ".ability-slots." + ability.getKey(), ability.getValue());
        }
        File target = dataFile; File folder = getDataFolder(); java.util.logging.Logger logger = getLogger();
        storageExecutor.execute(() -> writeYamlAtomically(target, snapshot, logger, "player data"));
    }
    private void loadTrusts(){
        if(!trustFile.exists())return;YamlConfiguration y=YamlConfiguration.loadConfiguration(trustFile);
        ConfigurationSection alliances=y.getConfigurationSection("alliances");
        if(alliances!=null){for(String key:alliances.getKeys(false))try{UUID id=UUID.fromString(key);Set<UUID> set=new HashSet<>();for(String v:y.getStringList("alliances."+key))try{set.add(UUID.fromString(v));}catch(IllegalArgumentException ignored){}trusts.put(id,set);}catch(IllegalArgumentException ignored){}}
        else {for(String key:y.getKeys(false))try{UUID id=UUID.fromString(key);Set<UUID> set=new HashSet<>();for(String v:y.getStringList(key))try{set.add(UUID.fromString(v));}catch(IllegalArgumentException ignored){}trusts.put(id,set);}catch(IllegalArgumentException ignored){}}
        ConfigurationSection pending=y.getConfigurationSection("requests");if(pending!=null)for(String recipient:pending.getKeys(false))try{UUID to=UUID.fromString(recipient);ConfigurationSection senders=pending.getConfigurationSection(recipient);if(senders==null)continue;Map<UUID,Long> map=new HashMap<>();for(String sender:senders.getKeys(false))try{long expiry=senders.getLong(sender);if(expiry>System.currentTimeMillis())map.put(UUID.fromString(sender),expiry);}catch(IllegalArgumentException ignored){}if(!map.isEmpty())requests.put(to,map);}catch(IllegalArgumentException ignored){}
    }
    private void saveTrusts() {
        if (trustFile == null) return;
        YamlConfiguration snapshot = new YamlConfiguration();
        for (var entry : trusts.entrySet()) snapshot.set("alliances." + entry.getKey(), entry.getValue().stream().map(UUID::toString).toList());
        long now = System.currentTimeMillis();
        for (var entry : requests.entrySet()) for (var request : entry.getValue().entrySet())
            if (request.getValue() > now) snapshot.set("requests." + entry.getKey() + "." + request.getKey(), request.getValue());
        File target = trustFile; File folder = getDataFolder(); java.util.logging.Logger logger = getLogger();
        storageExecutor.execute(() -> writeYamlAtomically(target, snapshot, logger, "trust data"));
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(args.length==0){tell(sender,"&d/anomaly roll, trust <player>, abilities, progress, give, setstage, upgrader, rerolltoken, cooldown, macecooldown <on|off>, reset, trader, reload");return true;}
        String sub=args[0].toLowerCase(Locale.ROOT);
        if(sub.equals("trust")){if(!(sender instanceof Player p)){tell(sender,"&cPlayers only.");return true;}if(!canUse(p))return true;trustCommand(p,args);return true;}
        if(sub.equals("abilities")){if(!(sender instanceof Player p)){tell(sender,"&cPlayers only.");return true;}if(!canUse(p))return true;PlayerData d=profile(p.getUniqueId());tell(p,"&dAnomaly: &f"+d.anomaly+" &7| Stage "+d.stage+" | Kills "+d.kills+" | Deaths "+d.deaths);tell(p,"&dSlot 1 — Main-hand Left Click: &f"+Objects.toString(abilityForInput(d,"left"),"Locked"));tell(p,"&dSlot 2 — Main-hand Right Click: &f"+Objects.toString(abilityForInput(d,"right"),"Locked"));tell(p,"&dSlot 3 — Offhand Right Click (Stage 3): &f"+Objects.toString(abilityForInput(d,"offhand"),"Locked"));tell(p,"&7Put your Anomaly item in your offhand with F or by clicking the offhand slot.");return true;}
        if(sub.equals("progress")){if(!(sender instanceof Player p)){tell(sender,"&cPlayers only.");return true;}if(!canUse(p))return true;PlayerData d=profile(p.getUniqueId());if(d.anomaly.isBlank()){tell(p,"&cYou do not have an Anomaly yet.");return true;}int stage2=Math.max(1,getConfig().getInt("settings.kills-stage-2",5));int stage3=Math.max(stage2,getConfig().getInt("settings.kills-stage-3",10));int deathLimit=Math.max(1,getConfig().getInt("settings.deaths-to-regress",5));tell(p,"&5&lAnomaly Progress");tell(p,"&dAnomaly: &f"+d.anomaly+" &7| &dStage: &f"+d.stage);if(d.stage>=3){tell(p,"&aStage 3 reached! &7You have unlocked the final stage.");}else{int target=d.stage==1?stage2:stage3;int next=d.stage+1;int remaining=Math.max(0,target-d.kills);tell(p,"&dNext Stage: &fStage "+next);tell(p,"&dKills: &f"+d.kills+"/"+target+" &7("+remaining+" more needed)");}if(d.stage>1){int deathsLeft=Math.max(0,deathLimit-d.deaths);tell(p,"&cDeaths until stage regression: &f"+deathsLeft+" &7("+d.deaths+"/"+deathLimit+")");}else{tell(p,"&cDeaths: &f"+d.deaths+"/"+deathLimit+" &7(Stage 1 cannot regress lower)");}return true;}
        if(sub.equals("roll")){if(!(sender instanceof Player p)){tell(sender,"&cPlayers only.");return true;}if(!canUse(p))return true;startRollAnimation(p);return true;}
        if(!admin(sender))return true;
        switch(sub){
            case "give","random"->{if(args.length<2||(sub.equals("give")&&args.length<3)){tell(sender,"&cUsage: /anomaly "+sub+" <player>"+(sub.equals("give")?" <VOID|VOLTAGE|AIR|PYRO|FROST|EARTH|NATURE|LIGHT|LUCK>":""));return true;}Player t=online(args[1]);if(t==null){tell(sender,"&cPlayer must be online.");return true;}String type=sub.equals("random")?randomAnomaly(profile(t.getUniqueId()).anomaly):args[2].toUpperCase(Locale.ROOT);if(!Set.of("VOID","VOLTAGE","AIR","PYRO","FROST","EARTH","NATURE","LIGHT","LUCK").contains(type)){tell(sender,"&cAnomaly must be VOID, VOLTAGE, AIR, PYRO, FROST, EARTH, NATURE, LIGHT, or LUCK.");return true;}assign(t,type);tell(sender,"&aAssigned "+type+" and gave "+t.getName()+" the matching Anomaly item.");}
            case "rollall"->{int count=0;for(Player t:Bukkit.getOnlinePlayers())if(profile(t.getUniqueId()).anomaly.isBlank()){startRollAnimation(t);count++;}tell(sender,"&aStarted Anomaly rolls for "+count+" eligible online players.");}
            case "setstage"->{if(args.length<3){tell(sender,"&cUsage: /anomaly setstage <player> <1-3>");return true;}Player t=online(args[1]);if(t==null){tell(sender,"&cPlayer must be online.");return true;}try{int stage=Integer.parseInt(args[2]);if(stage<1||stage>3){tell(sender,"&cStage must be 1, 2, or 3.");return true;}evolve(t,stage);saveAll();}catch(NumberFormatException ex){tell(sender,"&cStage must be 1, 2, or 3.");}}
            case "upgrader","rerolltoken","giveitem"->{if(args.length<2){tell(sender,"&cUsage: /anomaly "+sub+" <player> [stage|item]");return true;}if(sub.equals("upgrader")&&(args.length<3||!Set.of("2","3").contains(args[2]))){tell(sender,"&cUsage: /anomaly upgrader <player> <2|3>");return true;}if(sub.equals("giveitem")&&args.length<3){tell(sender,"&cUsage: /anomaly giveitem <player> <item>");return true;}Player t=online(args[1]);if(t==null){tell(sender,"&cPlayer must be online.");return true;}String kind=sub.equals("rerolltoken")?"REROLL":sub.equals("upgrader")?(args.length>2&&args[2].equals("3")?"UPGRADER_3":"UPGRADER_2"):args.length>2?args[2].toUpperCase(Locale.ROOT):"FRAGMENT";if(!Set.of("REROLL","UPGRADER_2","UPGRADER_3","FRAGMENT","CRYSTAL","CORE").contains(kind)){tell(sender,"&cItem must be FRAGMENT, CRYSTAL, CORE, REROLL, or an upgrader.");return true;}Map<Integer,org.bukkit.inventory.ItemStack> leftovers=t.getInventory().addItem(customItem(kind));leftovers.values().forEach(item->t.getWorld().dropItemNaturally(t.getLocation(),item));tell(sender,"&aItem given.");}
            case "reset" -> {
                if (args.length < 2) { tell(sender, "&cUsage: /anomaly reset <player>"); return true; }
                Player target = online(args[1]);
                if (target == null) { tell(sender, "&cPlayer must be online."); return true; }
                UUID id = target.getUniqueId();
                if (id.equals(voidDomainCasterId)) restoreVoidDomain();
                cancelPlayerAbilityTasks(id);
                org.bukkit.scheduler.BukkitTask roll = rollTasks.remove(id);
                if (roll != null) roll.cancel();
                rollingPlayers.remove(id);
                restoreNetherforgedArmor(target);
                data.remove(id);
                earthArmorReadyAt.remove(id); luckyDodgeReadyAt.remove(id); lightProtectionReadyAt.remove(id); secondDawnReadyAt.remove(id);
                airDoubleJumpCooldowns.remove(id);
                abilityDebounceNanos.remove(id);
                anomalyDeathSlots.remove(id);
                anomalyCursorOrigins.remove(id);
                stoneguardUntil.remove(id);
                reversalStored.remove(id);
                rimebrandCasters.entrySet().removeIf(entry -> entry.getValue().equals(id));
                rimebrandStacks.keySet().removeIf(victim -> !rimebrandCasters.containsKey(victim));
                updateVoidAttributes(target);
                refreshAirFlight(target);
                saveAll();
                tell(sender, "&aAnomaly progression reset for " + target.getName() + ". Inventory and unrelated player data were not changed.");
            }
            case "macecooldown" -> {
                if (args.length < 2 || !(args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
                    tell(sender, "&cUsage: /anomaly macecooldown <on|off>");
                    return true;
                }
                boolean enabled = args[1].equalsIgnoreCase("on");
                getConfig().set("settings.pvp.mace-cooldown-enabled", enabled);
                saveConfig();
                tell(sender, enabled
                        ? "&aMace cooldown enabled. Player-vs-player mace hits now trigger a 60-second cooldown."
                        : "&cMace cooldown disabled. Maces can be used without the plugin cooldown.");
            }
            case "cooldown"->{if(args.length<3){tell(sender,"&cUsage: /anomaly cooldown <player> <seconds>");return true;}Player t=online(args[1]);if(t==null){tell(sender,"&cPlayer must be online.");return true;}try{long now=System.currentTimeMillis();long seconds=Math.max(0,Math.min((Long.MAX_VALUE-now)/1000L,Long.parseLong(args[2])));long end=now+seconds*1000L;PlayerData d=profile(t.getUniqueId());for(String k:List.of("void-collapse","void-step","void-domain","lightning-strike","lightning-strike-plus","flash-dash","thunderstorm","thunder-dash","godstrike","air-dash","gale-burst","tempest-slam","flame-burst","magma-eruption","meteor-crash","rimebrand","crystal-arsenal","glacial-cataclysm","stoneguard","faultline","titans-grasp","seed-of-ruin","verdant-sanctuary","apex-bloom","revelation","radiant-sanctuary","divine-reversal","loaded-shot","fates-gamble","jackpot")){if(seconds==0)d.abilityCooldowns.remove(k);else d.abilityCooldowns.put(k,end);}saveAll();tell(sender,seconds==0?"&aAll ability cooldowns reset.":"&aAll ability cooldowns set to "+seconds+" seconds.");}catch(NumberFormatException ex){tell(sender,"&cSeconds must be a number.");}}
            case "ability"->{if(args.length<4){tell(sender,"&cUsage: /anomaly ability <player> <slot 1-3> <ability>");return true;}Player target=online(args[1]);if(target==null){tell(sender,"&cPlayer must be online.");return true;}int slot;try{slot=Integer.parseInt(args[2]);}catch(NumberFormatException ex){tell(sender,"&cSlot must be 1, 2, or 3.");return true;}if(slot<1||slot>3){tell(sender,"&cSlot must be 1, 2, or 3.");return true;}PlayerData td=profile(target.getUniqueId());if(slot==3&&td.stage<3){tell(sender,"&cSlot 3 is only available at Stage 3.");return true;}String chosen=args[3].toLowerCase(Locale.ROOT).replace('_','-');if(td.anomaly.isBlank()||!abilityAllowed(td.anomaly,chosen)){tell(sender,"&cThat ability does not belong to the target's Anomaly.");return true;}if(requiredStage(chosen)>td.stage){tell(sender,"&cThat ability requires Stage "+requiredStage(chosen)+".");return true;}td.abilitySlots.put(slot,chosen);saveAll();tell(sender,"&aSet "+target.getName()+" slot "+slot+" to "+chosen+". Slot 1=main-hand left, 2=main-hand right, 3=offhand right.");}
            case "reload"->{reloadConfig();getConfig().options().copyDefaults(true);saveConfig();registerRecipes();tell(sender,"&aConfiguration reloaded with missing values restored to defaults.");for(Player online:Bukkit.getOnlinePlayers()){updateVoidAttributes(online);refreshAirFlight(online);}}
            case "trader"->{if(args.length<2){tell(sender,"&cUsage: /anomaly trader <spawn|remove|respawn>");return true;}switch(args[1].toLowerCase(Locale.ROOT)){case "spawn"->{if(!(sender instanceof Player p)){tell(sender,"&cOnly a player can choose the Trader spawn location.");return true;}spawnTrader(p.getLocation());tell(sender,"&aAnomaly Trader spawned.");}case "remove"->{removeTrader();tell(sender,"&aAnomaly Trader removed. Its saved location is kept.");}case "respawn"->{if(traderLocation==null){tell(sender,"&cNo saved Trader location. Use /anomaly trader spawn first.");return true;}spawnTrader(traderLocation);tell(sender,"&aAnomaly Trader respawned.");}default->tell(sender,"&cUsage: /anomaly trader <spawn|remove|respawn>");}}
            default -> tell(sender,"&cUnknown command. Use /anomaly.");
        }return true;
    }

    private void trustCommand(Player p, String[] args) {
        if (args.length < 2) { tell(p, "&cUsage: /anomaly trust <player|accept|deny|remove|list|requests>"); return; }
        String action = args[1].toLowerCase(Locale.ROOT);
        UUID id = p.getUniqueId();
        if (!getConfig().getBoolean("settings.trust.enabled", true)) { tell(p, "&cThe Trust System is disabled."); return; }

        if (action.equals("list")) {
            Set<UUID> set = trusts.getOrDefault(id, Set.of());
            tell(p, "&dTrusted: &f" + set.stream().map(uuid -> {
                OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
                return offline.getName() == null ? uuid.toString() : offline.getName();
            }).toList());
            return;
        }
        if (action.equals("requests")) {
            Map<UUID, Long> pending = requests.getOrDefault(id, Map.of());
            long now = System.currentTimeMillis();
            tell(p, "&dPending requests: &f" + pending.entrySet().stream().filter(entry -> entry.getValue() > now)
                    .map(entry -> { String name = Bukkit.getOfflinePlayer(entry.getKey()).getName(); return name == null ? entry.getKey().toString() : name; }).toList());
            return;
        }
        if (args.length < 3) { tell(p, "&cSpecify a player."); return; }

        OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);
        UUID otherId = target.getUniqueId();
        Player other = target.getPlayer();
        if (otherId.equals(id)) { tell(p, "&cYou cannot trust yourself."); return; }

        if (action.equals("accept")) {
            Map<UUID, Long> pending = requests.get(id);
            Long expiry = pending == null ? null : pending.get(otherId);
            if (expiry == null || expiry < System.currentTimeMillis()) {
                if (pending != null) pending.remove(otherId);
                saveTrusts(); tell(p, "&cNo valid request from that player."); return;
            }
            int max = getConfig().getInt("settings.trust.max-trusted-players", 0);
            if (max > 0 && (trusts.getOrDefault(id, Set.of()).size() >= max || trusts.getOrDefault(otherId, Set.of()).size() >= max)) {
                pending.remove(otherId); saveTrusts(); tell(p, "&cOne of you has reached the trust limit."); return;
            }
            pending.remove(otherId);
            trusts.computeIfAbsent(id, key -> new HashSet<>()).add(otherId);
            trusts.computeIfAbsent(otherId, key -> new HashSet<>()).add(id);
            saveTrusts();
            tell(p, "&aYou are now mutually trusted with " + (target.getName() == null ? args[2] : target.getName()) + ".");
            if (other != null) tell(other, "&a" + p.getName() + " accepted your trust request.");
            return;
        }
        if (action.equals("deny")) {
            Map<UUID, Long> pending = requests.get(id);
            if (pending != null) pending.remove(otherId);
            saveTrusts(); tell(p, "&7Request denied.");
            if (other != null) tell(other, "&c" + p.getName() + " denied your trust request.");
            return;
        }
        if (action.equals("remove")) {
            Set<UUID> mine = trusts.get(id); if (mine != null) mine.remove(otherId);
            Set<UUID> theirs = trusts.get(otherId); if (theirs != null) theirs.remove(id);
            saveTrusts(); tell(p, "&cMutual trust removed.");
            if (other != null) tell(other, "&c" + p.getName() + " removed mutual trust.");
            return;
        }

        if (other == null || !other.isOnline()) { tell(p, "&cThat player must be online to receive a new request."); return; }
        long now = System.currentTimeMillis();
        PlayerData d = profile(id);
        if (trusted(id, otherId)) { tell(p, "&cAlready trusted."); return; }
        int max = getConfig().getInt("settings.trust.max-trusted-players", 0);
        if (max > 0 && (trusts.getOrDefault(id, Set.of()).size() >= max || trusts.getOrDefault(otherId, Set.of()).size() >= max)) {
            tell(p, "&cOne of you has reached the trust limit."); return;
        }
        Map<UUID, Long> pending = requests.computeIfAbsent(otherId, key -> new HashMap<>());
        Long existing = pending.get(id);
        if (existing != null && existing > now) { tell(p, "&cYou already have a pending request to that player."); return; }
        int maxPending = getConfig().getInt("settings.trust.max-pending-requests", 10);
        long pendingCount = pending.values().stream().filter(expiry -> expiry > now).count();
        if (maxPending > 0 && pendingCount >= maxPending) { tell(p, "&cThat player has too many pending trust requests."); return; }
        if (now - d.lastRequest < getConfig().getLong("settings.trust.request-cooldown-seconds", 15) * 1000L) {
            tell(p, "&cWait before sending another request."); return;
        }
        d.lastRequest = now;
        pending.put(id, now + getConfig().getLong("settings.trust.request-expiry-seconds", 120) * 1000L);
        saveTrusts();
        tell(p, "&aTrust request sent to " + other.getName() + ".");
        tell(other, "&d" + p.getName() + " wants to trust you. Use /anomaly trust accept " + p.getName() + ".");
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            suggestions.addAll(List.of("roll", "rollall", "abilities", "progress", "trust",
                    "give", "random", "setstage", "upgrader", "rerolltoken", "cooldown", "reset", "giveitem", "ability",
                    "trader", "macecooldown", "reload"));
        } else {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (args.length == 2) {
                switch (sub) {
                    case "trader" -> suggestions.addAll(List.of("spawn", "remove", "respawn"));
                    case "macecooldown" -> suggestions.addAll(List.of("on", "off"));
                    case "trust" -> { suggestions.addAll(List.of("accept", "deny", "remove", "list", "requests")); Bukkit.getOnlinePlayers().forEach(p -> suggestions.add(p.getName())); }
                    case "give", "random", "setstage", "upgrader", "rerolltoken", "cooldown", "reset", "giveitem", "ability" ->
                            Bukkit.getOnlinePlayers().forEach(p -> suggestions.add(p.getName()));
                }
            } else if (args.length == 3) {
                switch (sub) {
                    case "give" -> suggestions.addAll(List.of("VOID", "VOLTAGE", "AIR", "PYRO", "FROST", "EARTH", "NATURE", "LIGHT", "LUCK"));
                    case "upgrader" -> suggestions.addAll(List.of("2", "3"));
                    case "giveitem" -> suggestions.addAll(List.of("FRAGMENT", "CRYSTAL", "CORE", "REROLL", "UPGRADER_2", "UPGRADER_3"));
                    case "trust" -> Bukkit.getOnlinePlayers().forEach(p -> suggestions.add(p.getName()));
                    case "ability" -> suggestions.addAll(List.of("1", "2", "3"));
                    case "cooldown" -> suggestions.addAll(List.of("0", "10", "30", "60"));
                }
            } else if (args.length == 4 && sub.equals("ability")) {
                Player target=online(args[1]); if(target!=null){PlayerData td=profile(target.getUniqueId());for(String ability:List.of("void-collapse","void-step","void-domain","lightning-strike","lightning-strike-plus","flash-dash","thunderstorm","thunder-dash","godstrike","air-dash","gale-burst","tempest-slam","flame-burst","magma-eruption","meteor-crash","rimebrand","crystal-arsenal","glacial-cataclysm","stoneguard","faultline","titans-grasp","seed-of-ruin","verdant-sanctuary","apex-bloom","revelation","radiant-sanctuary","divine-reversal","loaded-shot","fates-gamble","jackpot"))if(abilityAllowed(td.anomaly,ability)&&requiredStage(ability)<=td.stage)suggestions.add(ability);}
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return suggestions.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix)).distinct().toList();
    }
}
