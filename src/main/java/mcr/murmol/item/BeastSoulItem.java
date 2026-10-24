package mcr.murmol.item;

import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item;

public class BeastSoulItem extends Item {
	public BeastSoulItem() {
		super(new Item.Properties().stacksTo(16).rarity(Rarity.RARE));
	}
}
