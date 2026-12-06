package com.pohplanner.data;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.Data;

/**
 * A buildable furniture option for a POH hotspot, including cache model metadata and material costs.
 */
@Data
public class PohFurniture
{
	private String id;
	private String name;
	private int level;
	private int builtObjectId;
	private boolean wallTypeSplit;
	private List<Integer> modelIds = Collections.emptyList();
	private Map<Integer, List<Integer>> variantModelIds = Collections.emptyMap();
	private List<Integer> colorFind = Collections.emptyList();
	private List<Integer> colorReplace = Collections.emptyList();
	private List<Integer> textureFind = Collections.emptyList();
	private List<Integer> textureReplace = Collections.emptyList();
	private int modelSizeX = 128;
	private int modelSizeY = 128;
	private int modelSizeZ = 128;
	private int ambient;
	private int contrast;
	private List<PohMaterial> materials = Collections.emptyList();
}
