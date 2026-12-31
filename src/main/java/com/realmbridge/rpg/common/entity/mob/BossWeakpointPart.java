package com.realmbridge.rpg.common.entity.mob;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.entity.PartEntity;
import org.jspecify.annotations.Nullable;

/**
 * NeoForge {@link PartEntity} weakpoint hitbox for multipart Boss encounters
 * (e.g. Boss 2 Mingyan {@code socket_head} 1.2x, {@code socket_torso} 1.0x,
 * {@code socket_claw_r}/{@code socket_claw_l} 1.0x, {@code socket_tail} 1.15x).
 * Routes incoming hits cleanly to the parent boss with per-socket damage and stagger multipliers.
 */
public class BossWeakpointPart<T extends Mob> extends PartEntity<T> {
    @FunctionalInterface
    public interface DamageRouter<T extends Mob> {
        boolean hurtPart(
            ServerLevel level,
            T parent,
            BossWeakpointPart<T> part,
            DamageSource source,
            float amount
        );
    }

    public record SocketSpec(
        String socketName,
        double localForwardOffset,
        double localSideOffset,
        double localYOffset,
        float width,
        float height,
        double damageMultiplier,
        double staggerMultiplier
    ) {}

    private final SocketSpec spec;
    private final EntityDimensions dimensions;
    private final DamageRouter<T> damageRouter;

    public BossWeakpointPart(T parent, SocketSpec spec, DamageRouter<T> damageRouter) {
        super(parent);
        this.spec = spec;
        this.dimensions = EntityDimensions.scalable(Math.max(0.4F, spec.width()), Math.max(0.4F, spec.height()));
        this.damageRouter = damageRouter;
        this.refreshDimensions();
    }

    public SocketSpec getSpec() {
        return this.spec;
    }

    public String getSocketName() {
        return this.spec.socketName();
    }

    public double getDamageMultiplier() {
        return this.spec.damageMultiplier();
    }

    public double getStaggerMultiplier() {
        return this.spec.staggerMultiplier();
    }

    public boolean isWeakpoint() {
        return this.spec.damageMultiplier() > 1.01;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // Part entities mirror state from their parent boss
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // Transient hitbox; never serialized independently
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        // Transient hitbox; never serialized independently
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public @Nullable ItemStack getPickResult() {
        return getParent().getPickResult();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isInvulnerableToBase(source) || !getParent().isAlive()) {
            return false;
        }
        return this.damageRouter.hurtPart(level, getParent(), this, source, amount);
    }

    @Override
    public boolean is(Entity other) {
        return this == other || getParent() == other;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.dimensions;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /**
     * Updates this part's world position from the parent boss's origin and body yaw.
     */
    public void syncToParentTransform() {
        T parent = getParent();
        double yawRad = Math.toRadians(parent.yBodyRot);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;

        double targetX = parent.getX() + fwdX * this.spec.localForwardOffset() + rightX * this.spec.localSideOffset();
        double targetY = parent.getY() + this.spec.localYOffset();
        double targetZ = parent.getZ() + fwdZ * this.spec.localForwardOffset() + rightZ * this.spec.localSideOffset();

        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.xOld = this.getX();
        this.yOld = this.getY();
        this.zOld = this.getZ();
        this.setPos(targetX, targetY, targetZ);
    }

    /**
     * Reusable multipart rig helper that builds {@link BossWeakpointPart} arrays from {@link RpgWorldModels.BossData}
     * (or canonical Boss 2 Mingyan socket presets) and ticks all socket transforms cleanly.
     */
    public static final class Rig<T extends Mob> {
        private final BossWeakpointPart<T>[] parts;

        @SuppressWarnings("unchecked")
        public Rig(T parent, List<SocketSpec> specs, DamageRouter<T> damageRouter) {
            this.parts = new BossWeakpointPart[specs.size()];
            for (int i = 0; i < specs.size(); i++) {
                this.parts[i] = new BossWeakpointPart<>(parent, specs.get(i), damageRouter);
            }
        }

        public BossWeakpointPart<T>[] getParts() {
            return this.parts;
        }

        public void tickTransforms() {
            for (BossWeakpointPart<T> part : this.parts) {
                part.syncToParentTransform();
            }
        }

        /**
         * Parses {@code part_socket_configs} from {@link RpgWorldModels.BossData#rawJson()}
         * and merges with canonical Mingyan socket offsets so head/horn/tail weakpoints align visually.
         */
        public static List<SocketSpec> specsFromBossData(RpgWorldModels.@Nullable BossData bossData) {
            List<SocketSpec> specs = new ArrayList<>();
            if (bossData != null && bossData.rawJson() != null
                && bossData.rawJson().has("part_socket_configs")
                && bossData.rawJson().get("part_socket_configs").isJsonArray()) {
                for (JsonElement el : bossData.rawJson().getAsJsonArray("part_socket_configs")) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject obj = el.getAsJsonObject();
                    String name = obj.has("socket") ? obj.get("socket").getAsString() : "socket_torso";
                    double dmgMult = obj.has("damage_mult") ? obj.get("damage_mult").getAsDouble() : 1.0;
                    float radius = obj.has("radius") ? obj.get("radius").getAsFloat() : 1.0F;
                    specs.add(defaultLayoutForSocket(name, dmgMult, radius));
                }
            }
            if (specs.isEmpty()) {
                return defaultMingyanSpecs();
            }
            return List.copyOf(specs);
        }

        public static List<SocketSpec> defaultMingyanSpecs() {
            return List.of(
                new SocketSpec("socket_head", 1.15, 0.0, 3.35, 1.25F, 1.15F, 1.25, 1.35),
                new SocketSpec("socket_torso", 0.0, 0.0, 1.65, 1.85F, 2.00F, 1.00, 1.00),
                new SocketSpec("socket_claw_r", 0.75, 1.35, 1.35, 1.10F, 1.25F, 1.05, 1.10),
                new SocketSpec("socket_claw_l", 0.75, -1.35, 1.35, 1.10F, 1.25F, 1.05, 1.10),
                new SocketSpec("socket_tail", -1.65, 0.0, 0.95, 1.20F, 1.00F, 1.15, 1.20)
            );
        }

        private static SocketSpec defaultLayoutForSocket(String name, double dmgMult, float radius) {
            float diameter = Math.max(0.75F, radius * 1.15F);
            return switch (name) {
                case "socket_head", "socket_horn" ->
                    new SocketSpec(name, 1.15, 0.0, 3.35, diameter, diameter, Math.max(1.2, dmgMult), 1.35);
                case "socket_claw_r" ->
                    new SocketSpec(name, 0.75, 1.35, 1.35, diameter, diameter * 1.1F, dmgMult, 1.10);
                case "socket_claw_l" ->
                    new SocketSpec(name, 0.75, -1.35, 1.35, diameter, diameter * 1.1F, dmgMult, 1.10);
                case "socket_tail", "socket_tail_blade" ->
                    new SocketSpec(name, -1.65, 0.0, 0.95, diameter, diameter * 0.9F, Math.max(1.15, dmgMult), 1.20);
                default ->
                    new SocketSpec(name, 0.0, 0.0, 1.65, Math.max(1.4F, diameter), Math.max(1.8F, diameter), dmgMult, 1.0);
            };
        }
    }
}
