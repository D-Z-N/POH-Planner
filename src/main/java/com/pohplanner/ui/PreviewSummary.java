package com.pohplanner.ui;

import com.pohplanner.preview.HotspotKey;
import java.util.List;
import lombok.Value;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * Thread-safe snapshot of a previewed furniture item and its pre-resolved material prices/icons
 * for rendering on the Swing EDT.
 */
@Value
public class PreviewSummary
{
	HotspotKey key;
	String roomName;
	String hotspotName;
	String furnitureName;
	int level;
	boolean visible;
	long itemTotalCost;
	List<MaterialLine> materials;

	@Value
	public static class MaterialLine
	{
		int itemId;
		String name;
		int quantity;
		long unitPrice;
		AsyncBufferedImage icon;
	}
}
