package com.realmbridge.rpg.common.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Structured RPG equipment metadata stored in DataComponent {@code realmbridge:equipment_data}.
 * Aligned with docs/02 §2, §3, §4 and @assets-pack contract (#7, #10).
 */
public record RpgEquipmentData(
    String templateId,
    int itemLevel,
    String rarity,
    int enhanceLevel,
    int blessProgress,
    List<AffixInstance> affixes,
    List<String> gemSockets,
    String setId,
    boolean bound
) {
    public record AffixInstance(
        String affixId,
        String statKey,
        String operation,
        int tier,
        double value
    ) {
        public static final Codec<AffixInstance> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("affix_id").forGetter(AffixInstance::affixId),
            Codec.STRING.fieldOf("stat_key").forGetter(AffixInstance::statKey),
            Codec.STRING.optionalFieldOf("operation", "flat").forGetter(AffixInstance::operation),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(AffixInstance::tier),
            Codec.DOUBLE.fieldOf("value").forGetter(AffixInstance::value)
        ).apply(inst, AffixInstance::new));
    }

    public record GemData(
        String gemId,
        String system,
        String element,
        int tier
    ) {
        public static final Codec<GemData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("gem_id").forGetter(GemData::gemId),
            Codec.STRING.optionalFieldOf("system", "western").forGetter(GemData::system),
            Codec.STRING.optionalFieldOf("element", "fire").forGetter(GemData::element),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(GemData::tier)
        ).apply(inst, GemData::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, GemData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);
    }

    public static final RpgEquipmentData EMPTY = new RpgEquipmentData(
        "", 1, "common", 0, 0, List.of(), List.of(), "", false
    );

    public static final Codec<RpgEquipmentData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
        Codec.STRING.fieldOf("template_id").forGetter(RpgEquipmentData::templateId),
        Codec.INT.optionalFieldOf("item_level", 1).forGetter(RpgEquipmentData::itemLevel),
        Codec.STRING.optionalFieldOf("rarity", "common").forGetter(RpgEquipmentData::rarity),
        Codec.INT.optionalFieldOf("enhance_level", 0).forGetter(RpgEquipmentData::enhanceLevel),
        Codec.INT.optionalFieldOf("bless_progress", 0).forGetter(RpgEquipmentData::blessProgress),
        AffixInstance.CODEC.listOf().optionalFieldOf("affixes", List.of()).forGetter(RpgEquipmentData::affixes),
        Codec.STRING.listOf().optionalFieldOf("gem_sockets", List.of()).forGetter(RpgEquipmentData::gemSockets),
        Codec.STRING.optionalFieldOf("set_id", "").forGetter(RpgEquipmentData::setId),
        Codec.BOOL.optionalFieldOf("bound", false).forGetter(RpgEquipmentData::bound)
    ).apply(inst, RpgEquipmentData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, RpgEquipmentData> STREAM_CODEC =
        ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public RpgEquipmentData withEnhanceLevel(int newEnhanceLevel) {
        int clamped = Math.max(0, Math.min(15, newEnhanceLevel));
        return new RpgEquipmentData(
            this.templateId, this.itemLevel, this.rarity, clamped, this.blessProgress,
            this.affixes, this.gemSockets, this.setId, this.bound
        );
    }
}
