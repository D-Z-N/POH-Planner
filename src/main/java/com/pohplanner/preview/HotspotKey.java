package com.pohplanner.preview;

import lombok.Value;
import net.runelite.api.coords.LocalPoint;

/**
 * Uniquely identifies a POH hotspot instance by plane, local coordinates, and hotspot object ID.
 */
@Value
public class HotspotKey
{
	int plane;
	int localX;
	int localY;
	int hotspotObjectId;

	public static HotspotKey of(int plane, LocalPoint localPoint, int hotspotObjectId)
	{
		return new HotspotKey(plane, localPoint.getX(), localPoint.getY(), hotspotObjectId);
	}
}
