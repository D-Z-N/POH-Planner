package com.pohplanner.preview;

import com.pohplanner.PohPlannerConfig;
import com.pohplanner.data.PohFurniture;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.coords.LocalPoint;

/**
 * Builds translucent ghost models from the local game cache and manages {@link RuneLiteObject} instances.
 */
@Slf4j
@Singleton
public class PreviewRenderer
{
	private final Client client;
	private final PohPlannerConfig config;

	@Inject
	public PreviewRenderer(Client client, PohPlannerConfig config)
	{
		this.client = client;
		this.config = config;
	}

	/**
	 * Creates and activates a translucent {@link RuneLiteObject}. Must be called on the client thread.
	 */
	public RuneLiteObject spawnGhost(
		PohFurniture furniture,
		int hotspotObjectId,
		boolean cornerWall,
		LocalPoint localPoint,
		int plane,
		int orientation)
	{
		Model model = buildGhostModel(furniture, hotspotObjectId, cornerWall);
		if (model == null)
		{
			log.debug("Could not build ghost model for {}", furniture.getName());
			return null;
		}

		RuneLiteObject rlo = client.createRuneLiteObject();
		rlo.setModel(model);
		rlo.setLocation(localPoint, plane);
		rlo.setOrientation(orientation);
		rlo.setActive(true);
		return rlo;
	}

	/**
	 * Rebuilds models for all ghosts in a preview (e.g. when opacity changes). Must be called on the client thread.
	 */
	public void updateGhostOpacity(ActivePreview preview)
	{
		if (preview.getGhosts() == null)
		{
			return;
		}
		for (ActivePreview.GhostInstance ghost : preview.getGhosts())
		{
			if (ghost.getRuneLiteObject() == null)
			{
				continue;
			}
			Model model = buildGhostModel(preview.getFurniture(), ghost.getHotspotObjectId(), ghost.isCornerWall());
			if (model != null)
			{
				ghost.getRuneLiteObject().setModel(model);
			}
		}
	}

	/**
	 * Deactivates all {@link RuneLiteObject} instances in a preview. Must be called on the client thread.
	 */
	public void despawnGhosts(ActivePreview preview)
	{
		setGhostsVisible(preview, false);
	}

	/**
	 * Shows or hides all {@link RuneLiteObject} instances in a preview. Must be called on the client thread.
	 */
	public void setGhostsVisible(ActivePreview preview, boolean visible)
	{
		if (preview == null || preview.getGhosts() == null)
		{
			return;
		}
		for (ActivePreview.GhostInstance ghost : preview.getGhosts())
		{
			if (ghost.getRuneLiteObject() != null)
			{
				ghost.getRuneLiteObject().setActive(visible);
			}
		}
	}

	private Model buildGhostModel(PohFurniture furniture, int hotspotObjectId, boolean cornerWall)
	{
		List<Integer> modelIds = resolveModelIds(furniture, hotspotObjectId, cornerWall);
		if (modelIds.isEmpty())
		{
			return null;
		}

		List<ModelData> loaded = new ArrayList<>(modelIds.size());
		for (Integer id : modelIds)
		{
			if (id != null && id > 0)
			{
				ModelData md = client.loadModelData(id);
				if (md != null)
				{
					loaded.add(md);
				}
			}
		}
		if (loaded.isEmpty())
		{
			return null;
		}

		ModelData modelData = loaded.size() == 1
			? loaded.get(0)
			: client.mergeModels(loaded.toArray(new ModelData[0]), loaded.size());
		if (modelData == null)
		{
			return null;
		}

		applyColorReplacements(modelData, furniture.getColorFind(), furniture.getColorReplace(), false);
		applyColorReplacements(modelData, furniture.getTextureFind(), furniture.getTextureReplace(), true);

		int sx = furniture.getModelSizeX(), sy = furniture.getModelSizeY(), sz = furniture.getModelSizeZ();
		if (sx > 0 && sy > 0 && sz > 0 && (sx != 128 || sy != 128 || sz != 128))
		{
			modelData.scale(sx, sy, sz);
		}

		modelData = applyTranslucency(modelData, config.ghostOpacity());
		return modelData.light(
			ModelData.DEFAULT_AMBIENT + furniture.getAmbient(),
			ModelData.DEFAULT_CONTRAST + furniture.getContrast(),
			-50, -10, -50);
	}

	private static List<Integer> resolveModelIds(PohFurniture furniture, int hotspotObjectId, boolean cornerWall)
	{
		Map<Integer, List<Integer>> variants = furniture.getVariantModelIds();
		if (variants != null && variants.containsKey(hotspotObjectId))
		{
			List<Integer> ids = variants.get(hotspotObjectId);
			if (ids != null && !ids.isEmpty())
			{
				return ids;
			}
		}

		List<Integer> base = furniture.getModelIds();
		if (base == null || base.isEmpty())
		{
			return Collections.emptyList();
		}
		if (furniture.isWallTypeSplit() && base.size() >= 2)
		{
			return Collections.singletonList(cornerWall ? base.get(1) : base.get(0));
		}
		return base;
	}

	private static void applyColorReplacements(
		ModelData modelData, List<Integer> find, List<Integer> replace, boolean texture)
	{
		if (find == null || replace == null || find.isEmpty())
		{
			return;
		}
		if (texture)
		{
			modelData.cloneTextures();
		}
		else
		{
			modelData.cloneColors();
		}
		int count = Math.min(find.size(), replace.size());
		for (int i = 0; i < count; i++)
		{
			short from = (short) find.get(i).intValue();
			short to = (short) replace.get(i).intValue();
			if (texture)
			{
				modelData.retexture(from, to);
			}
			else
			{
				modelData.recolor(from, to);
			}
		}
	}

	private static ModelData applyTranslucency(ModelData modelData, int opacityPercent)
	{
		int alpha = Math.round(255f * (100 - Math.max(10, Math.min(90, opacityPercent))) / 100f);
		ModelData cloned = modelData.cloneTransparencies(true);
		byte[] transparencies = cloned.getFaceTransparencies();
		if (transparencies != null)
		{
			for (int i = 0; i < transparencies.length; i++)
			{
				transparencies[i] = (byte) Math.max(transparencies[i] & 0xFF, alpha);
			}
		}
		return cloned;
	}
}
