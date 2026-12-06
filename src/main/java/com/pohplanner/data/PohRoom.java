package com.pohplanner.data;

import java.util.Collections;
import java.util.List;
import lombok.Data;

/**
 * A POH room containing buildable hotspots.
 */
@Data
public class PohRoom
{
	private String id;
	private String name;
	private List<PohHotspot> hotspots = Collections.emptyList();
}
