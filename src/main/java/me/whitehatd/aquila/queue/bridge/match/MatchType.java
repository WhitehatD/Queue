package me.whitehatd.aquila.queue.bridge.match;

import lombok.Getter;
import org.bukkit.Material;

@Getter
public enum MatchType {

    ONE_VS_ONE(Material.IRON_SWORD),
    TWO_VS_TWO(Material.GOLDEN_SWORD),
    THREE_VS_THREE(Material.DIAMOND_SWORD),
    FOUR_VS_FOUR(Material.NETHERITE_SWORD),
    PARTY_VS_PARTY(Material.NETHER_STAR);

    private final Material material;

    MatchType(Material material) {
        this.material = material;
    }
}
