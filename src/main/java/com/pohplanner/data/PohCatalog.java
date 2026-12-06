package com.pohplanner.data;

import java.util.Collections;
import java.util.List;
import lombok.Data;

/**
 * Root container for bundled static POH room, hotspot, furniture, and material data.
 */
@Data
public class PohCatalog
{
	private List<PohRoom> rooms = Collections.emptyList();
}
