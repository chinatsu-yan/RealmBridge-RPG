package com.realmbridge.rpg.common.network.m4;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Shared client/server immutable view DTOs carried by M4 S2C packets.
 * Zero client-only imports so both dedicated server and client can serialize cleanly.
 */
public final class M4PacketViews {
    private M4PacketViews() {}

    public record RewardItemView(
        String itemId,
        String nameKey,
        String rarity,
        int count
    ) {
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.itemId);
            buf.writeUtf(this.nameKey);
            buf.writeUtf(this.rarity);
            buf.writeVarInt(this.count);
        }

        public static RewardItemView read(RegistryFriendlyByteBuf buf) {
            return new RewardItemView(
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readVarInt()
            );
        }
    }

    public record QuestPreviewView(
        String questId,
        String nameKey,
        String summaryKey,
        String questType,
        int xpReward,
        int goldReward,
        boolean unlockFlaskCharge,
        List<String> objectiveDescKeys,
        List<RewardItemView> rewardItems
    ) {
        public static final QuestPreviewView EMPTY =
            new QuestPreviewView("", "", "", "", 0, 0, false, List.of(), List.of());

        public boolean isPresent() {
            return this.questId != null && !this.questId.isBlank();
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.questId);
            buf.writeUtf(this.nameKey);
            buf.writeUtf(this.summaryKey);
            buf.writeUtf(this.questType);
            buf.writeVarInt(this.xpReward);
            buf.writeVarInt(this.goldReward);
            buf.writeBoolean(this.unlockFlaskCharge);
            buf.writeVarInt(this.objectiveDescKeys.size());
            for (String k : this.objectiveDescKeys) {
                buf.writeUtf(k);
            }
            buf.writeVarInt(this.rewardItems.size());
            for (RewardItemView item : this.rewardItems) {
                item.write(buf);
            }
        }

        public static QuestPreviewView read(RegistryFriendlyByteBuf buf) {
            String questId = buf.readUtf();
            String nameKey = buf.readUtf();
            String summaryKey = buf.readUtf();
            String questType = buf.readUtf();
            int xp = buf.readVarInt();
            int gold = buf.readVarInt();
            boolean flask = buf.readBoolean();
            int objCount = buf.readVarInt();
            List<String> objKeys = new ArrayList<>(objCount);
            for (int i = 0; i < objCount; i++) {
                objKeys.add(buf.readUtf());
            }
            int itemCount = buf.readVarInt();
            List<RewardItemView> items = new ArrayList<>(itemCount);
            for (int i = 0; i < itemCount; i++) {
                items.add(RewardItemView.read(buf));
            }
            return new QuestPreviewView(
                questId, nameKey, summaryKey, questType, xp, gold, flask,
                List.copyOf(objKeys), List.copyOf(items)
            );
        }
    }

    public record DialogueOptionView(
        String optionId,
        String textKey,
        String fallbackLabel,
        String optionType,
        String actionType,
        String actionTarget,
        QuestPreviewView questPreview
    ) {
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.optionId);
            buf.writeUtf(this.textKey);
            buf.writeUtf(this.fallbackLabel);
            buf.writeUtf(this.optionType);
            buf.writeUtf(this.actionType);
            buf.writeUtf(this.actionTarget);
            buf.writeBoolean(this.questPreview != null && this.questPreview.isPresent());
            if (this.questPreview != null && this.questPreview.isPresent()) {
                this.questPreview.write(buf);
            }
        }

        public static DialogueOptionView read(RegistryFriendlyByteBuf buf) {
            String optionId = buf.readUtf();
            String textKey = buf.readUtf();
            String fallback = buf.readUtf();
            String optionType = buf.readUtf();
            String actionType = buf.readUtf();
            String actionTarget = buf.readUtf();
            boolean hasPreview = buf.readBoolean();
            QuestPreviewView preview = hasPreview ? QuestPreviewView.read(buf) : QuestPreviewView.EMPTY;
            return new DialogueOptionView(optionId, textKey, fallback, optionType, actionType, actionTarget, preview);
        }
    }

    public record ShopOfferView(
        String offerId,
        String itemId,
        String itemNameKey,
        String itemDescKey,
        String rarity,
        int count,
        String currencyType,
        int price,
        int requiredLevel,
        int dailyLimit,
        int boughtToday
    ) {
        public boolean isPityTokenOffer() {
            return "token_ashen_crest".equals(this.currencyType) || "token_taixu_token".equals(this.currencyType);
        }

        public int remainingToday() {
            return this.dailyLimit <= 0 ? -1 : Math.max(0, this.dailyLimit - this.boughtToday);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.offerId);
            buf.writeUtf(this.itemId);
            buf.writeUtf(this.itemNameKey);
            buf.writeUtf(this.itemDescKey);
            buf.writeUtf(this.rarity);
            buf.writeVarInt(this.count);
            buf.writeUtf(this.currencyType);
            buf.writeVarInt(this.price);
            buf.writeVarInt(this.requiredLevel);
            buf.writeVarInt(this.dailyLimit);
            buf.writeVarInt(this.boughtToday);
        }

        public static ShopOfferView read(RegistryFriendlyByteBuf buf) {
            return new ShopOfferView(
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt()
            );
        }
    }

    public record QuestObjectiveView(
        String objectiveId,
        String type,
        String targetId,
        String descKey,
        int currentCount,
        int requiredCount,
        boolean hasWaypoint,
        int waypointX,
        int waypointY,
        int waypointZ
    ) {
        public boolean isCompleted() {
            return this.currentCount >= Math.max(1, this.requiredCount);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.objectiveId);
            buf.writeUtf(this.type);
            buf.writeUtf(this.targetId);
            buf.writeUtf(this.descKey);
            buf.writeVarInt(this.currentCount);
            buf.writeVarInt(this.requiredCount);
            buf.writeBoolean(this.hasWaypoint);
            if (this.hasWaypoint) {
                buf.writeVarInt(this.waypointX);
                buf.writeVarInt(this.waypointY);
                buf.writeVarInt(this.waypointZ);
            }
        }

        public static QuestObjectiveView read(RegistryFriendlyByteBuf buf) {
            String objId = buf.readUtf();
            String type = buf.readUtf();
            String target = buf.readUtf();
            String descKey = buf.readUtf();
            int cur = buf.readVarInt();
            int req = buf.readVarInt();
            boolean hasWp = buf.readBoolean();
            int wx = 0, wy = 0, wz = 0;
            if (hasWp) {
                wx = buf.readVarInt();
                wy = buf.readVarInt();
                wz = buf.readVarInt();
            }
            return new QuestObjectiveView(objId, type, target, descKey, cur, req, hasWp, wx, wy, wz);
        }
    }

    public record QuestView(
        String questId,
        String questType,
        int chapter,
        String nameKey,
        String summaryKey,
        String descKey,
        String regionId,
        String regionNameKey,
        String giverNpcId,
        String giverNpcNameKey,
        String turnInNpcId,
        String turnInNpcNameKey,
        int requiredLevel,
        String status, // "ready" | "active" | "available" | "completed" | "locked"
        boolean pinned,
        boolean abandonable,
        int xpReward,
        int goldReward,
        boolean unlockFlaskCharge,
        List<QuestObjectiveView> objectives,
        List<RewardItemView> rewardItems
    ) {
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.questId);
            buf.writeUtf(this.questType);
            buf.writeVarInt(this.chapter);
            buf.writeUtf(this.nameKey);
            buf.writeUtf(this.summaryKey);
            buf.writeUtf(this.descKey);
            buf.writeUtf(this.regionId);
            buf.writeUtf(this.regionNameKey);
            buf.writeUtf(this.giverNpcId);
            buf.writeUtf(this.giverNpcNameKey);
            buf.writeUtf(this.turnInNpcId);
            buf.writeUtf(this.turnInNpcNameKey);
            buf.writeVarInt(this.requiredLevel);
            buf.writeUtf(this.status);
            buf.writeBoolean(this.pinned);
            buf.writeBoolean(this.abandonable);
            buf.writeVarInt(this.xpReward);
            buf.writeVarInt(this.goldReward);
            buf.writeBoolean(this.unlockFlaskCharge);
            buf.writeVarInt(this.objectives.size());
            for (QuestObjectiveView obj : this.objectives) {
                obj.write(buf);
            }
            buf.writeVarInt(this.rewardItems.size());
            for (RewardItemView item : this.rewardItems) {
                item.write(buf);
            }
        }

        public static QuestView read(RegistryFriendlyByteBuf buf) {
            String questId = buf.readUtf();
            String questType = buf.readUtf();
            int chapter = buf.readVarInt();
            String nameKey = buf.readUtf();
            String summaryKey = buf.readUtf();
            String descKey = buf.readUtf();
            String regionId = buf.readUtf();
            String regionNameKey = buf.readUtf();
            String giverNpcId = buf.readUtf();
            String giverNpcNameKey = buf.readUtf();
            String turnInNpcId = buf.readUtf();
            String turnInNpcNameKey = buf.readUtf();
            int reqLv = buf.readVarInt();
            String status = buf.readUtf();
            boolean pinned = buf.readBoolean();
            boolean abandonable = buf.readBoolean();
            int xp = buf.readVarInt();
            int gold = buf.readVarInt();
            boolean flask = buf.readBoolean();
            int objCount = buf.readVarInt();
            List<QuestObjectiveView> objs = new ArrayList<>(objCount);
            for (int i = 0; i < objCount; i++) {
                objs.add(QuestObjectiveView.read(buf));
            }
            int itemCount = buf.readVarInt();
            List<RewardItemView> items = new ArrayList<>(itemCount);
            for (int i = 0; i < itemCount; i++) {
                items.add(RewardItemView.read(buf));
            }
            return new QuestView(
                questId, questType, chapter, nameKey, summaryKey, descKey,
                regionId, regionNameKey, giverNpcId, giverNpcNameKey, turnInNpcId, turnInNpcNameKey,
                reqLv, status, pinned, abandonable, xp, gold, flask,
                List.copyOf(objs), List.copyOf(items)
            );
        }
    }

    public record WaystoneView(
        String waystoneId,
        String nameKey,
        String regionId,
        String regionNameKey,
        int x,
        int y,
        int z,
        boolean unlocked
    ) {
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(this.waystoneId);
            buf.writeUtf(this.nameKey);
            buf.writeUtf(this.regionId);
            buf.writeUtf(this.regionNameKey);
            buf.writeVarInt(this.x);
            buf.writeVarInt(this.y);
            buf.writeVarInt(this.z);
            buf.writeBoolean(this.unlocked);
        }

        public static WaystoneView read(RegistryFriendlyByteBuf buf) {
            return new WaystoneView(
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean()
            );
        }
    }
}
