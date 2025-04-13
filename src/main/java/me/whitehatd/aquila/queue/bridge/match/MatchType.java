package me.whitehatd.aquila.queue.bridge.match;

import lombok.Getter;
import org.bukkit.Material;

@Getter
public enum MatchType {

    ONE_VS_ONE("1v1", Material.IRON_SWORD),
    TWO_VS_TWO("2v2",Material.GOLDEN_SWORD),
    THREE_VS_THREE("3v3", Material.DIAMOND_SWORD),
    FOUR_VS_FOUR("4v4", Material.NETHERITE_SWORD),
    PARTY_VS_PARTY("Party vs Party", Material.NETHER_STAR);

    private final Material material;
    private final String name;

    MatchType(String name, Material material) {
        this.material = material;
        this.name = name;
    }
}
