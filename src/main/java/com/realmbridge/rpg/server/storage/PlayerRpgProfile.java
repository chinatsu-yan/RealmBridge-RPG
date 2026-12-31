package com.realmbridge.rpg.server.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Complete persistent player RPG profile aligned with docs/06 §5.1.
 * Serialized via NeoForge AttachmentType (MapCodec) with copyOnDeath and StreamCodec sync.
 */
public record PlayerRpgProfile(
    Basics basics,
    ClassProgress classProgress,
    FlaskProgress flaskProgress,
    EquipmentExtras equipmentExtras,
    QuestState questState
) {
    public static final int MAX_LEVEL = 30;
    public static final int ACCESSORY_SLOT_COUNT = 4; // 0=necklace, 1=ring_left, 2=ring_right, 3=relic

    public record Basics(
        int level,
        long xp,
        long gold,
        int ashenCrests,
        int taixuTokens,
        int dailyDoubleUsed,
        long lastDailyResetEpochDay
    ) {
        public static final Basics DEFAULT = new Basics(1, 0L, 100L, 0, 0, 0, 0L);

        public static final Codec<Basics> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(Basics::level),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(Basics::xp),
            Codec.LONG.optionalFieldOf("gold", 100L).forGetter(Basics::gold),
            Codec.INT.optionalFieldOf("ashen_crests", 0).forGetter(Basics::ashenCrests),
            Codec.INT.optionalFieldOf("taixu_tokens", 0).forGetter(Basics::taixuTokens),
            Codec.INT.optionalFieldOf("daily_double_used", 0).forGetter(Basics::dailyDoubleUsed),
            Codec.LONG.optionalFieldOf("last_daily_reset_epoch_day", 0L).forGetter(Basics::lastDailyResetEpochDay)
        ).apply(inst, Basics::new));
    }

    public record ClassProgress(
        String archetypeId,
        String branchId,
        String specializationId,
        int availableTalentPoints,
        List<String> unlockedTalents
    ) {
        public static final ClassProgress DEFAULT = new ClassProgress("", "", "", 0, List.of());

        public static final Codec<ClassProgress> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.optionalFieldOf("archetype_id", "").forGetter(ClassProgress::archetypeId),
            Codec.STRING.optionalFieldOf("branch_id", "").forGetter(ClassProgress::branchId),
            Codec.STRING.optionalFieldOf("specialization_id", "").forGetter(ClassProgress::specializationId),
            Codec.INT.optionalFieldOf("available_talent_points", 0).forGetter(ClassProgress::availableTalentPoints),
            Codec.STRING.listOf().optionalFieldOf("unlocked_talents", List.of()).forGetter(ClassProgress::unlockedTalents)
        ).apply(inst, ClassProgress::new));
    }

    public record FlaskProgress(
        int charges,
        int maxCharges,
        double healRatio,
        String style
    ) {
        public static final FlaskProgress DEFAULT = new FlaskProgress(3, 3, 0.35, "western");

        public static final Codec<FlaskProgress> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("charges", 3).forGetter(FlaskProgress::charges),
            Codec.INT.optionalFieldOf("max_charges", 3).forGetter(FlaskProgress::maxCharges),
            Codec.DOUBLE.optionalFieldOf("heal_ratio", 0.35).forGetter(FlaskProgress::healRatio),
            Codec.STRING.optionalFieldOf("style", "western").forGetter(FlaskProgress::style)
        ).apply(inst, FlaskProgress::new));
    }

    public record EquipmentExtras(
        List<ItemStack> accessorySlots,
        List<ItemStack> lootOverflow
    ) {
        public static final EquipmentExtras DEFAULT = new EquipmentExtras(List.of(), List.of());

        public static final Codec<EquipmentExtras> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ItemStack.OPTIONAL_CODEC.listOf()
                .optionalFieldOf("accessory_slots", List.of())
                .forGetter(EquipmentExtras::accessorySlots),
            ItemStack.OPTIONAL_CODEC.listOf()
                .optionalFieldOf("loot_overflow", List.of())
                .forGetter(EquipmentExtras::lootOverflow)
        ).apply(inst, EquipmentExtras::normalized));

        public static EquipmentExtras normalized(List<ItemStack> accessories, List<ItemStack> overflow) {
            List<ItemStack> safeAccessories = accessories == null ? List.of() : List.copyOf(accessories);
            List<ItemStack> safeOverflow = overflow == null ? List.of() : List.copyOf(overflow);
            return new EquipmentExtras(safeAccessories, safeOverflow);
        }

        public ItemStack getAccessory(int slotIndex) {
            if (slotIndex < 0 || slotIndex >= this.accessorySlots.size()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = this.accessorySlots.get(slotIndex);
            return stack == null ? ItemStack.EMPTY : stack;
        }
    }

    public record QuestState(
        Map<String, Map<String, Integer>> activeObjectives,
        List<String> completedQuests,
        List<String> pinnedQuests,
        List<String> dailyBounties,
        List<String> unlockedWaystones
    ) {
        public static final QuestState DEFAULT = new QuestState(
            Map.of(), List.of(), List.of(), List.of(), List.of()
        );

        private static final Codec<Map<String, Integer>> OBJECTIVE_MAP_CODEC =
            Codec.unboundedMap(Codec.STRING, Codec.INT);

        public static final Codec<QuestState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.unboundedMap(Codec.STRING, OBJECTIVE_MAP_CODEC)
                .optionalFieldOf("active_objectives", Map.of())
                .forGetter(QuestState::activeObjectives),
            Codec.STRING.listOf().optionalFieldOf("completed_quests", List.of()).forGetter(QuestState::completedQuests),
            Codec.STRING.listOf().optionalFieldOf("pinned_quests", List.of()).forGetter(QuestState::pinnedQuests),
            Codec.STRING.listOf().optionalFieldOf("daily_bounties", List.of()).forGetter(QuestState::dailyBounties),
            Codec.STRING.listOf().optionalFieldOf("unlocked_waystones", List.of()).forGetter(QuestState::unlockedWaystones)
        ).apply(inst, QuestState::new));
    }

    public static final PlayerRpgProfile DEFAULT = new PlayerRpgProfile(
        Basics.DEFAULT,
        ClassProgress.DEFAULT,
        FlaskProgress.DEFAULT,
        EquipmentExtras.DEFAULT,
        QuestState.DEFAULT
    );

    public static final MapCodec<PlayerRpgProfile> MAP_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
        Basics.CODEC.optionalFieldOf("basics", Basics.DEFAULT).forGetter(PlayerRpgProfile::basics),
        ClassProgress.CODEC.optionalFieldOf("class_progress", ClassProgress.DEFAULT).forGetter(PlayerRpgProfile::classProgress),
        FlaskProgress.CODEC.optionalFieldOf("flask_progress", FlaskProgress.DEFAULT).forGetter(PlayerRpgProfile::flaskProgress),
        EquipmentExtras.CODEC.optionalFieldOf("equipment_extras", EquipmentExtras.DEFAULT).forGetter(PlayerRpgProfile::equipmentExtras),
        QuestState.CODEC.optionalFieldOf("quest_state", QuestState.DEFAULT).forGetter(PlayerRpgProfile::questState)
    ).apply(inst, PlayerRpgProfile::new));

    public static final Codec<PlayerRpgProfile> CODEC = MAP_CODEC.codec();

    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerRpgProfile> STREAM_CODEC =
        ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public int level() {
        return Math.max(1, Math.min(MAX_LEVEL, this.basics.level()));
    }

    public PlayerRpgProfile withLevel(int newLevel) {
        int clamped = Math.max(1, Math.min(MAX_LEVEL, newLevel));
        Basics updated = new Basics(
            clamped, this.basics.xp(), this.basics.gold(),
            this.basics.ashenCrests(), this.basics.taixuTokens(),
            this.basics.dailyDoubleUsed(), this.basics.lastDailyResetEpochDay()
        );
        return new PlayerRpgProfile(updated, this.classProgress, this.flaskProgress, this.equipmentExtras, this.questState);
    }

    public PlayerRpgProfile withClassSelection(String archetypeId, String branchId, String specializationId) {
        ClassProgress updated = new ClassProgress(
            archetypeId == null ? "" : archetypeId,
            branchId == null ? "" : branchId,
            specializationId == null ? "" : specializationId,
            this.classProgress.availableTalentPoints(),
            this.classProgress.unlockedTalents()
        );
        return new PlayerRpgProfile(this.basics, updated, this.flaskProgress, this.equipmentExtras, this.questState);
    }

    public PlayerRpgProfile withFlaskCharges(int charges) {
        int clamped = Math.max(0, Math.min(this.flaskProgress.maxCharges(), charges));
        FlaskProgress updated = new FlaskProgress(
            clamped, this.flaskProgress.maxCharges(), this.flaskProgress.healRatio(), this.flaskProgress.style()
        );
        return new PlayerRpgProfile(this.basics, this.classProgress, updated, this.equipmentExtras, this.questState);
    }

    public PlayerRpgProfile withRefilledFlasks() {
        return withFlaskCharges(this.flaskProgress.maxCharges());
    }

    public PlayerRpgProfile withAccessorySlot(int slotIndex, ItemStack stack) {
        if (slotIndex < 0 || slotIndex >= ACCESSORY_SLOT_COUNT) {
            return this;
        }
        List<ItemStack> next = new ArrayList<>(this.equipmentExtras.accessorySlots());
        while (next.size() < ACCESSORY_SLOT_COUNT) {
            next.add(ItemStack.EMPTY);
        }
        next.set(slotIndex, stack == null ? ItemStack.EMPTY : stack.copy());
        EquipmentExtras updated = EquipmentExtras.normalized(next, this.equipmentExtras.lootOverflow());
        return new PlayerRpgProfile(this.basics, this.classProgress, this.flaskProgress, updated, this.questState);
    }

    public PlayerRpgProfile withUnlockedWaystone(String waystoneId) {
        if (waystoneId == null || waystoneId.isBlank() || this.questState.unlockedWaystones().contains(waystoneId)) {
            return this;
        }
        List<String> next = new ArrayList<>(this.questState.unlockedWaystones());
        next.add(waystoneId);
        QuestState updated = new QuestState(
            new LinkedHashMap<>(this.questState.activeObjectives()),
            this.questState.completedQuests(),
            this.questState.pinnedQuests(),
            this.questState.dailyBounties(),
            List.copyOf(next)
        );
        return new PlayerRpgProfile(this.basics, this.classProgress, this.flaskProgress, this.equipmentExtras, updated);
    }
}
