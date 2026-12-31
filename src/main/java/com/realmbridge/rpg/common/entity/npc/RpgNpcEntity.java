package com.realmbridge.rpg.common.entity.npc;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.registry.RpgItems;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Invulnerable, non-pushable RealmBridge RPG NPC entity (9 core NPCs across Starwave Nexus & wild zones).
 * Dedicated-server safe; persists via MC 26.1.2 {@link ValueInput} / {@link ValueOutput}.
 */
public class RpgNpcEntity extends PathfinderMob {
    public static final String ENTITY_ID = "rpg_npc";
    private static final double LOOK_AT_PLAYER_RANGE = 7.5;

    private static final EntityDataAccessor<String> DATA_NPC_ID =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_SYSTEM =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_ROLE =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_TITLE_KEY =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_SKIN_TEXTURE =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_SLIM_ARMS =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_HOME_YAW =
        SynchedEntityData.defineId(RpgNpcEntity.class, EntityDataSerializers.FLOAT);

    private static volatile BiConsumer<ServerPlayer, RpgNpcEntity> interactionHandler = null;

    private double anchorX = Double.NaN;
    private double anchorY = Double.NaN;
    private double anchorZ = Double.NaN;

    public RpgNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
        this.setInvulnerable(true);
        this.setNoAi(false);
    }

    public static void setInteractionHandler(BiConsumer<ServerPlayer, RpgNpcEntity> handler) {
        interactionHandler = handler;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 100.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void registerGoals() {
        // Stationary NPCs rotate cleanly in tick() rather than pathfinding away from their station.
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_NPC_ID, "");
        builder.define(DATA_SYSTEM, "hybrid");
        builder.define(DATA_ROLE, "guide");
        builder.define(DATA_TITLE_KEY, "");
        builder.define(DATA_SKIN_TEXTURE, "");
        builder.define(DATA_SLIM_ARMS, false);
        builder.define(DATA_HOME_YAW, 0.0F);
    }

    /**
     * Applies full datapack metadata, localized display name, facing yaw, and iconic held 3D weapon model.
     */
    public void configureFromProfile(NpcProfileData profile) {
        if (profile == null) {
            return;
        }
        setNpcId(profile.id());
        setSystem(profile.system());
        setRole(profile.role());
        setTitleKey(profile.titleKey());
        setCustomName(Component.translatable(profile.nameKey()));
        setCustomNameVisible(true);

        JsonObject raw = profile.rawJson();
        float yaw = 0.0F;
        if (raw != null && raw.has("yaw") && raw.get("yaw").isJsonPrimitive()) {
            yaw = raw.get("yaw").getAsFloat();
        }
        setHomeYaw(yaw);
        this.setYRot(yaw);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);

        if (raw != null && raw.has("appearance") && raw.get("appearance").isJsonObject()) {
            JsonObject app = raw.getAsJsonObject("appearance");
            if (app.has("skin_texture") && app.get("skin_texture").isJsonPrimitive()) {
                setSkinTexture(app.get("skin_texture").getAsString());
            }
            if (app.has("slim_arms") && app.get("slim_arms").isJsonPrimitive()) {
                setSlimArms(app.get("slim_arms").getAsBoolean());
            }
            if (app.has("held_item_id") && app.get("held_item_id").isJsonPrimitive()) {
                String heldId = app.get("held_item_id").getAsString();
                if (!heldId.isBlank()) {
                    equipVisualItem(heldId);
                }
            }
        }
        setAnchorPos(this.getX(), this.getY(), this.getZ());
    }

    private void equipVisualItem(String itemId) {
        boolean offhand = itemId.startsWith("offhand_");
        ItemStack visual = new ItemStack(offhand ? RpgItems.RPG_OFFHAND.get() : RpgItems.RPG_WEAPON.get());
        visual.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, itemId));
        this.setItemSlot(offhand ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND, visual);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
    }

    public void setAnchorPos(double x, double y, double z) {
        this.anchorX = x;
        this.anchorY = y;
        this.anchorZ = z;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);

        if (!this.level().isClientSide()) {
            if (Double.isNaN(this.anchorX)) {
                setAnchorPos(this.getX(), this.getY(), this.getZ());
            } else if (this.distanceToSqr(this.anchorX, this.anchorY, this.anchorZ) > 0.04) {
                this.setPos(this.anchorX, this.anchorY, this.anchorZ);
            }
            this.setHealth(this.getMaxHealth());

            // Smoothly face nearest player within 7.5 blocks; otherwise return to home yaw
            Player nearest = this.level().getNearestPlayer(this, LOOK_AT_PLAYER_RANGE);
            if (nearest != null) {
                double dx = nearest.getX() - this.getX();
                double dy = nearest.getEyeY() - this.getEyeY();
                double dz = nearest.getZ() - this.getZ();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
                float targetPitch = (float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
                float nextHead = Mth.approachDegrees(this.yHeadRot, targetYaw, 14.0F);
                float nextBody = Mth.approachDegrees(this.yBodyRot, targetYaw, 8.0F);
                this.setYHeadRot(nextHead);
                this.setYBodyRot(nextBody);
                this.setYRot(nextBody);
                this.setXRot(Mth.clamp(Mth.approachDegrees(this.getXRot(), targetPitch, 10.0F), -35.0F, 35.0F));
            } else {
                float home = getHomeYaw();
                float nextHead = Mth.approachDegrees(this.yHeadRot, home, 6.0F);
                float nextBody = Mth.approachDegrees(this.yBodyRot, home, 6.0F);
                this.setYHeadRot(nextHead);
                this.setYBodyRot(nextBody);
                this.setYRot(nextBody);
                this.setXRot(Mth.approachDegrees(this.getXRot(), 0.0F, 6.0F));
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BiConsumer<ServerPlayer, RpgNpcEntity> handler = interactionHandler;
            if (handler != null) {
                handler.accept(serverPlayer, this);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isInvulnerable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity source) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
        // Non-pushable RPG NPC
    }

    @Override
    public void push(double xa, double ya, double za) {
        // Non-pushable RPG NPC
    }

    @Override
    public void push(Vec3 impulse) {
        // Non-pushable RPG NPC
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("NpcId", getNpcId());
        output.putString("NpcSystem", getSystem());
        output.putString("NpcRole", getRole());
        output.putString("NpcTitleKey", getTitleKey());
        output.putString("NpcSkinTexture", getSkinTexture());
        output.putBoolean("NpcSlimArms", isSlimArms());
        output.putFloat("NpcHomeYaw", getHomeYaw());
        if (!Double.isNaN(this.anchorX)) {
            output.putDouble("AnchorX", this.anchorX);
            output.putDouble("AnchorY", this.anchorY);
            output.putDouble("AnchorZ", this.anchorZ);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setNpcId(input.getStringOr("NpcId", ""));
        setSystem(input.getStringOr("NpcSystem", "hybrid"));
        setRole(input.getStringOr("NpcRole", "guide"));
        setTitleKey(input.getStringOr("NpcTitleKey", ""));
        setSkinTexture(input.getStringOr("NpcSkinTexture", ""));
        setSlimArms(input.getBooleanOr("NpcSlimArms", false));
        setHomeYaw(input.getFloatOr("NpcHomeYaw", 0.0F));
        this.anchorX = input.getDoubleOr("AnchorX", this.getX());
        this.anchorY = input.getDoubleOr("AnchorY", this.getY());
        this.anchorZ = input.getDoubleOr("AnchorZ", this.getZ());
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    public String getNpcId() {
        return this.entityData.get(DATA_NPC_ID);
    }

    public void setNpcId(String npcId) {
        this.entityData.set(DATA_NPC_ID, npcId == null ? "" : npcId);
    }

    public String getSystem() {
        return this.entityData.get(DATA_SYSTEM);
    }

    public void setSystem(String system) {
        this.entityData.set(DATA_SYSTEM, system == null ? "hybrid" : system);
    }

    public String getRole() {
        return this.entityData.get(DATA_ROLE);
    }

    public void setRole(String role) {
        this.entityData.set(DATA_ROLE, role == null ? "guide" : role);
    }

    public String getTitleKey() {
        return this.entityData.get(DATA_TITLE_KEY);
    }

    public void setTitleKey(String titleKey) {
        this.entityData.set(DATA_TITLE_KEY, titleKey == null ? "" : titleKey);
    }

    public String getSkinTexture() {
        return this.entityData.get(DATA_SKIN_TEXTURE);
    }

    public void setSkinTexture(String skinTexture) {
        this.entityData.set(DATA_SKIN_TEXTURE, skinTexture == null ? "" : skinTexture);
    }

    public boolean isSlimArms() {
        return this.entityData.get(DATA_SLIM_ARMS);
    }

    public void setSlimArms(boolean slimArms) {
        this.entityData.set(DATA_SLIM_ARMS, slimArms);
    }

    public float getHomeYaw() {
        return this.entityData.get(DATA_HOME_YAW);
    }

    public void setHomeYaw(float homeYaw) {
        this.entityData.set(DATA_HOME_YAW, homeYaw);
    }
}
