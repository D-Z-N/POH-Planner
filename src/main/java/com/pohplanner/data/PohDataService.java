package com.pohplanner.data;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Loads and indexes static POH room, hotspot, furniture, and material data from bundled resources.
 */
@Slf4j
@Singleton
public class PohDataService
{
	private static final String RESOURCE_PATH = "/com/pohplanner/poh-data.json";

	private final Gson gson;
	private PohCatalog catalog = new PohCatalog();
	private final Map<Integer, PohHotspot> hotspotByObjectId = new HashMap<>();
	private final Map<String, PohRoom> roomByHotspotId = new HashMap<>();

	@Inject
	public PohDataService(Gson gson)
	{
		this.gson = gson;
	}

	/**
	 * Loads the bundled POH catalog JSON into memory and builds lookup indices.
	 */
	public void load()
	{
		hotspotByObjectId.clear();
		roomByHotspotId.clear();

		try (InputStream stream = PohDataService.class.getResourceAsStream(RESOURCE_PATH))
		{
			if (stream == null)
			{
				log.warn("Missing bundled POH data resource: {}", RESOURCE_PATH);
				return;
			}
			try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8))
			{
				PohCatalog loaded = gson.fromJson(reader, PohCatalog.class);
				if (loaded != null && loaded.getRooms() != null)
				{
					catalog = loaded;
				}
			}
		}
		catch (IOException e)
		{
			log.error("Failed to load bundled POH data resource", e);
			return;
		}

		for (PohRoom room : catalog.getRooms())
		{
			if (room.getHotspots() == null)
			{
				continue;
			}
			for (PohHotspot hotspot : room.getHotspots())
			{
				roomByHotspotId.put(hotspot.getId(), room);
				if (hotspot.getHotspotObjectIds() == null)
				{
					continue;
				}
				for (Integer objectId : hotspot.getHotspotObjectIds())
				{
					if (objectId != null)
					{
						hotspotByObjectId.put(objectId, hotspot);
					}
				}
			}
		}

		log.info("Loaded {} POH rooms and {} hotspot object mappings",
			catalog.getRooms().size(), hotspotByObjectId.size());
	}

	public List<PohRoom> getRooms()
	{
		return catalog.getRooms() != null ? catalog.getRooms() : Collections.emptyList();
	}

	public PohHotspot getHotspotByObjectId(int objectId)
	{
		return hotspotByObjectId.get(objectId);
	}

	public PohRoom getRoomForHotspot(PohHotspot hotspot)
	{
		return hotspot != null ? roomByHotspotId.get(hotspot.getId()) : null;
	}
}
