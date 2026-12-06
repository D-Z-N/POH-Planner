package com.pohplanner.preview;

import com.pohplanner.data.PohFurniture;
import com.pohplanner.data.PohHotspot;
import com.pohplanner.data.PohRoom;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import net.runelite.api.Renderable;
import net.runelite.api.RuneLiteObject;

/**
 * Represents an active client-side 3D furniture preview (single hotspot or room-wide group).
 */
@Data
@AllArgsConstructor
public class ActivePreview
{
	private final HotspotKey key;
	private final PohRoom room;
	private final PohHotspot hotspot;
	private PohFurniture furniture;
	private boolean visible;
	private final List<GhostInstance> ghosts;
	private final List<Renderable> hiddenRenderables;

	@Data
	@AllArgsConstructor
	public static class GhostInstance
	{
		private final int hotspotObjectId;
		private final boolean cornerWall;
		private final RuneLiteObject runeLiteObject;
	}
}
