package com.realmbridge.rpg.common.data;

import com.realmbridge.rpg.common.data.RpgEquipmentModels.AffixData;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.GemDataDef;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.ItemTemplateData;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.SetData;
import com.realmbridge.rpg.common.data.RpgWorldModels.BossData;
import com.realmbridge.rpg.common.data.RpgWorldModels.DialogueData;
import com.realmbridge.rpg.common.data.RpgWorldModels.DungeonData;
import com.realmbridge.rpg.common.data.RpgWorldModels.EliteAffixData;
import com.realmbridge.rpg.common.data.RpgWorldModels.LootTableData;
import com.realmbridge.rpg.common.data.RpgWorldModels.MobData;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.data.RpgWorldModels.RegionData;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable snapshot holding all 15 data-driven RPG directories loaded from data/realmbridge/rpg/**.
 */
public record RpgDataRegistry(
    Map<String, RpgClassData> classes,
    Map<String, RpgSkillData> skills,
    Map<String, ItemTemplateData> itemTemplates,
    Map<String, AffixData> itemAffixes,
    Map<String, GemDataDef> itemGems,
    Map<String, SetData> itemSets,
    Map<String, MobData> mobEntities,
    Map<String, EliteAffixData> mobAffixes,
    Map<String, BossData> mobBosses,
    Map<String, LootTableData> mobLootTables,
    Map<String, DungeonData> dungeons,
    Map<String, RegionData> regions,
    Map<String, NpcProfileData> npcProfiles,
    Map<String, DialogueData> npcDialogues,
    Map<String, QuestData> npcQuests
) {
    public static final RpgDataRegistry EMPTY = new RpgDataRegistry(
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of()
    );

    public Optional<RpgClassData> findClass(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.classes.get(id));
    }

    public Optional<RpgSkillData> findSkill(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.skills.get(id));
    }

    public Optional<ItemTemplateData> findItemTemplate(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.itemTemplates.get(id));
    }

    public Optional<GemDataDef> findGem(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.itemGems.get(id));
    }

    public Optional<SetData> findSet(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.itemSets.get(id));
    }

    public Optional<BossData> findBoss(String id) {
        return id == null || id.isBlank() ? Optional.empty() : Optional.ofNullable(this.mobBosses.get(id));
    }

    public int totalEntries() {
        return this.classes.size()
            + this.skills.size()
            + this.itemTemplates.size()
            + this.itemAffixes.size()
            + this.itemGems.size()
            + this.itemSets.size()
            + this.mobEntities.size()
            + this.mobAffixes.size()
            + this.mobBosses.size()
            + this.mobLootTables.size()
            + this.dungeons.size()
            + this.regions.size()
            + this.npcProfiles.size()
            + this.npcDialogues.size()
            + this.npcQuests.size();
    }

    public String summaryString() {
        return String.format(
            "total=%d [classes=%d, skills=%d, items=%d, affixes=%d, gems=%d, sets=%d, mobs=%d, eliteAffixes=%d, bosses=%d, loot=%d, dungeons=%d, regions=%d, npcs=%d, dialogues=%d, quests=%d]",
            totalEntries(),
            this.classes.size(), this.skills.size(), this.itemTemplates.size(), this.itemAffixes.size(),
            this.itemGems.size(), this.itemSets.size(), this.mobEntities.size(), this.mobAffixes.size(),
            this.mobBosses.size(), this.mobLootTables.size(), this.dungeons.size(), this.regions.size(),
            this.npcProfiles.size(), this.npcDialogues.size(), this.npcQuests.size()
        );
    }

    public static <V> Map<String, V> immutableCopy(Map<String, V> source) {
        return Collections.unmodifiableMap(source);
    }
}
