package com.pohplanner.data;

import java.util.Collections;
import java.util.List;
import lombok.Data;

/**
 * A POH building hotspot (e.g. Pool space, Altar space) and its valid furniture options.
 */
@Data
public class PohHotspot
{
	private String id;
	private String name;
	private boolean roomWide;
	private List<Integer> hotspotObjectIds = Collections.emptyList();
	private List<PohFurniture> furniture = Collections.emptyList();
}
