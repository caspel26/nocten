package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import dev.caspel.nocten.fabric.StationSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 26.3: a trade offer is a plain vanilla button that inherits its drawing (Button.Plain.extractContents), so this mixin
 * gives TradeOfferButton its own override that only brackets the inherited drawing: while it runs, StationSkin swaps
 * the generic button sprites for the Nocten trade row; every other button keeps vanilla's. An override rather than an
 * injection into Button.Plain, which LabyMod loads before Nocten's mixins are registered; TradeOfferButton loads with
 * the merchant screen. The marker is what ContainerSkin checks before skinning the merchant.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton")
public abstract class MerchantTradeMixin extends Button.Plain implements ContainerSkin.StationHooked {
	private MerchantTradeMixin() { super(0, 0, 0, 0, null, null, null); }

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		StationSkin.tradeButton(true);
		try {
			super.extractContents(g, mouseX, mouseY, a);
		} finally {
			StationSkin.tradeButton(false);
		}
	}
}
