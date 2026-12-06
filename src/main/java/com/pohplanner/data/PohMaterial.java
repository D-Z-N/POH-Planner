package com.pohplanner.data;

import lombok.Data;

/**
 * A material item and quantity required to build a piece of POH furniture.
 */
@Data
public class PohMaterial
{
	private int itemId;
	private String name;
	private int quantity;
	private int fallbackPrice;
}
