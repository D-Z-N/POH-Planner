package com.pohplanner;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

/**
 * Configuration for POH Planner.
 */
@ConfigGroup(PohPlannerConfig.GROUP)
public interface PohPlannerConfig extends Config
{
	String GROUP = "poh-planner";

	@Range(min = 10, max = 90)
	@ConfigItem(
		keyName = "ghostOpacity",
		name = "Ghost Opacity (%)",
		description = "Opacity percentage of 3D previewed furniture (higher = more solid)."
	)
	default int ghostOpacity()
	{
		return 55;
	}

	@ConfigItem(
		keyName = "clearOnLeavePoh",
		name = "Clear previews on leaving POH",
		description = "Automatically clear active 3D previews and planned items when exiting your Player-Owned House."
	)
	default boolean clearOnLeavePoh()
	{
		return true;
	}
}
