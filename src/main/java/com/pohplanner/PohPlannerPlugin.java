package com.pohplanner;

import com.google.inject.Provides;
import com.pohplanner.data.PohDataService;
import com.pohplanner.data.PohFurniture;
import com.pohplanner.data.PohHotspot;
import com.pohplanner.data.PohMaterial;
import com.pohplanner.data.PohRoom;
import com.pohplanner.preview.ActivePreview;
import com.pohplanner.preview.HotspotKey;
import com.pohplanner.preview.PreviewRenderer;
import com.pohplanner.ui.PohPlannerPanel;
import com.pohplanner.ui.PreviewSummary;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Renderable;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.callback.Hooks;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;

/**
 * POH Planner plugin: adds a Building Mode Preview submenu for POH hotspots,
 * renders translucent 3D furniture ghosts, and tracks material/GP costs.
 */
@Slf4j
@PluginDescriptor(
	name = "POH Planner",
	description = "Preview POH furniture in 3D while in Building Mode and calculate total material and GP costs.",
	tags = {"poh", "construction", "house", "planner", "preview"}
)
public class PohPlannerPlugin extends Plugin
{
	private static final int POH_ROOM_SIZE = 8;

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ClientToolbar clientToolbar;
	@Inject private ItemManager itemManager;
	@Inject private Hooks hooks;
	@Inject private PohPlannerConfig config;
	@Inject private PohDataService pohDataService;
	@Inject private PreviewRenderer previewRenderer;

	private final Map<HotspotKey, ActivePreview> activePreviews = new LinkedHashMap<>();
	private final Set<Renderable> hiddenRenderables = new HashSet<>();
	private final Hooks.RenderableDrawListener renderableDrawListener =
		(renderable, drawingUI) -> !hiddenRenderables.contains(renderable);

	private PohPlannerPanel panel;
	private NavigationButton navButton;

	@Provides
	PohPlannerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PohPlannerConfig.class);
	}

	@Override
	protected void startUp()
	{
		pohDataService.load();

		panel = new PohPlannerPanel(
			key -> clientThread.invokeLater(() -> togglePreviewVisibility(key)),
			key -> clientThread.invokeLater(() -> removePreview(key)),
			() -> clientThread.invokeLater(this::clearAllPreviews)
		);

		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/pohplanner/icon.png");
		navButton = NavigationButton.builder()
			.tooltip("POH Planner")
			.icon(icon)
			.priority(6)
			.panel(panel)
			.build();

		clientToolbar.addNavigation(navButton);
		hooks.registerRenderableDrawListener(renderableDrawListener);
		log.info("POH Planner started");
	}

	@Override
	protected void shutDown()
	{
		hooks.unregisterRenderableDrawListener(renderableDrawListener);
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		clientThread.invokeLater(this::clearAllPreviews);
		panel = null;
		log.info("POH Planner stopped");
	}

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (client.getVarbitValue(VarbitID.POH_BUILDING_MODE) != 1 || !"Build".equals(event.getOption()))
		{
			return;
		}

		int objectId = event.getIdentifier();
		PohHotspot hotspot = pohDataService.getHotspotByObjectId(objectId);
		if (hotspot == null || hotspot.getFurniture() == null || hotspot.getFurniture().isEmpty())
		{
			return;
		}

		int sceneX = event.getActionParam0();
		int sceneY = event.getActionParam1();
		TileObject tileObject = findTileObject(sceneX, sceneY, objectId);
		if (tileObject == null)
		{
			return;
		}

		HotspotKey key = buildHotspotKey(hotspot, tileObject.getPlane(), sceneX, sceneY, tileObject.getLocalLocation(), objectId);
		ActivePreview existing = activePreviews.get(key);

		MenuEntry previewEntry = client.getMenu().createMenuEntry(-1)
			.setOption("Preview")
			.setTarget(event.getTarget())
			.setType(MenuAction.RUNELITE);

		Menu subMenu = previewEntry.createSubMenu();
		if (existing != null)
		{
			subMenu.createMenuEntry(-1)
				.setOption("<col=ff6666>Clear preview</col>")
				.setType(MenuAction.RUNELITE)
				.onClick(e -> removePreview(key));
		}

		for (PohFurniture furniture : hotspot.getFurniture())
		{
			boolean selected = existing != null && existing.getFurniture().getId().equals(furniture.getId());
			String label = selected ? "<col=00ff00>" + furniture.getName() + "</col>" : furniture.getName();
			subMenu.createMenuEntry(-1)
				.setOption(label)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> selectPreview(key, hotspot, furniture, tileObject, sceneX, sceneY));
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN
			|| (state == GameState.LOGGED_IN && config.clearOnLeavePoh() && !client.isInInstancedRegion()))
		{
			clearAllPreviews();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (PohPlannerConfig.GROUP.equals(event.getGroup()) && "ghostOpacity".equals(event.getKey()))
		{
			clientThread.invokeLater(() -> activePreviews.values().forEach(previewRenderer::updateGhostOpacity));
		}
	}

	private void selectPreview(
		HotspotKey key,
		PohHotspot hotspot,
		PohFurniture furniture,
		TileObject clickedObject,
		int sceneX,
		int sceneY)
	{
		releasePreview(activePreviews.remove(key));

		List<TileObject> targets = hotspot.isRoomWide()
			? findRoomHotspotObjects(hotspot, clickedObject.getPlane(), sceneX, sceneY)
			: Collections.singletonList(clickedObject);

		List<ActivePreview.GhostInstance> ghosts = new ArrayList<>();
		List<Renderable> hidden = new ArrayList<>();

		for (TileObject target : targets)
		{
			if (isLCornerWall(target) && !"obsidian_fence".equals(furniture.getId()))
			{
				WallObject wall = (WallObject) target;
				spawnAndTrack(furniture, target, false, wallBitToJau(wall.getOrientationA()), ghosts, hidden);
				spawnAndTrack(furniture, target, false, wallBitToJau(wall.getOrientationB()), ghosts, hidden);
			}
			else
			{
				spawnAndTrack(furniture, target, isCornerWall(target), resolveOrientation(target), ghosts, hidden);
			}
		}

		if (!ghosts.isEmpty())
		{
			hiddenRenderables.addAll(hidden);
			PohRoom room = pohDataService.getRoomForHotspot(hotspot);
			activePreviews.put(key, new ActivePreview(key, room, hotspot, furniture, true, ghosts, hidden));
		}
		refreshPanel();
	}

	private void togglePreviewVisibility(HotspotKey key)
	{
		ActivePreview preview = activePreviews.get(key);
		if (preview == null)
		{
			return;
		}
		boolean nextVisible = !preview.isVisible();
		preview.setVisible(nextVisible);
		previewRenderer.setGhostsVisible(preview, nextVisible);
		if (preview.getHiddenRenderables() != null)
		{
			if (nextVisible)
			{
				hiddenRenderables.addAll(preview.getHiddenRenderables());
			}
			else
			{
				hiddenRenderables.removeAll(preview.getHiddenRenderables());
			}
		}
		refreshPanel();
	}

	private void removePreview(HotspotKey key)
	{
		ActivePreview removed = activePreviews.remove(key);
		if (removed != null)
		{
			releasePreview(removed);
			refreshPanel();
		}
	}

	private void clearAllPreviews()
	{
		if (activePreviews.isEmpty() && hiddenRenderables.isEmpty())
		{
			return;
		}
		activePreviews.values().forEach(this::releasePreview);
		activePreviews.clear();
		hiddenRenderables.clear();
		refreshPanel();
	}

	private void releasePreview(ActivePreview preview)
	{
		if (preview == null)
		{
			return;
		}
		previewRenderer.despawnGhosts(preview);
		if (preview.getHiddenRenderables() != null)
		{
			hiddenRenderables.removeAll(preview.getHiddenRenderables());
		}
	}

	private void refreshPanel()
	{
		if (panel == null)
		{
			return;
		}
		List<PreviewSummary> summaries = new ArrayList<>(activePreviews.size());
		for (ActivePreview preview : activePreviews.values())
		{
			PohFurniture furn = preview.getFurniture();
			List<PreviewSummary.MaterialLine> matLines = new ArrayList<>();
			long itemTotal = 0L;

			if (furn.getMaterials() != null)
			{
				for (PohMaterial mat : furn.getMaterials())
				{
					long unitPrice = resolveUnitPrice(mat);
					itemTotal += unitPrice * mat.getQuantity();
					matLines.add(new PreviewSummary.MaterialLine(
						mat.getItemId(),
						mat.getName(),
						mat.getQuantity(),
						unitPrice,
						itemManager.getImage(mat.getItemId(), 1, false)));
				}
			}

			summaries.add(new PreviewSummary(
				preview.getKey(),
				preview.getRoom() != null ? preview.getRoom().getName() : null,
				preview.getHotspot().getName(),
				furn.getName(),
				furn.getLevel(),
				preview.isVisible(),
				itemTotal,
				matLines));
		}

		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.updatePreviews(summaries);
			}
		});
	}

	private long resolveUnitPrice(PohMaterial mat)
	{
		if (mat.getItemId() == ItemID.COINS)
		{
			return 1L;
		}
		long gePrice = itemManager.getItemPrice(mat.getItemId());
		return gePrice > 0 ? gePrice : Math.max(0, mat.getFallbackPrice());
	}

	private static HotspotKey buildHotspotKey(
		PohHotspot hotspot, int plane, int sceneX, int sceneY, LocalPoint localPoint, int objectId)
	{
		if (hotspot.isRoomWide())
		{
			return new HotspotKey(plane, sceneX / POH_ROOM_SIZE, sceneY / POH_ROOM_SIZE, hotspot.getId().hashCode());
		}
		return HotspotKey.of(plane, localPoint, objectId);
	}

	private Tile[][][] getSceneTiles()
	{
		WorldView wv = client.getTopLevelWorldView();
		return (wv != null && wv.getScene() != null) ? wv.getScene().getTiles() : null;
	}

	private TileObject findTileObject(int sceneX, int sceneY, int objectId)
	{
		Tile[][][] tiles = getSceneTiles();
		int plane = client.getTopLevelWorldView() != null ? client.getTopLevelWorldView().getPlane() : -1;
		if (tiles == null || plane < 0 || plane >= tiles.length
			|| sceneX < 0 || sceneX >= tiles[plane].length
			|| sceneY < 0 || sceneY >= tiles[plane][sceneX].length)
		{
			return null;
		}

		final TileObject[] match = new TileObject[1];
		forEachTileObject(tiles[plane][sceneX][sceneY], obj ->
		{
			if (match[0] == null && obj.getId() == objectId)
			{
				match[0] = obj;
			}
		});
		return match[0];
	}

	private List<TileObject> findRoomHotspotObjects(PohHotspot hotspot, int plane, int sceneX, int sceneY)
	{
		Tile[][][] tiles = getSceneTiles();
		if (tiles == null || plane < 0 || plane >= tiles.length)
		{
			return Collections.emptyList();
		}

		Set<Integer> ids = new HashSet<>(hotspot.getHotspotObjectIds());
		int startX = (sceneX / POH_ROOM_SIZE) * POH_ROOM_SIZE;
		int startY = (sceneY / POH_ROOM_SIZE) * POH_ROOM_SIZE;
		int endX = Math.min(tiles[plane].length, startX + POH_ROOM_SIZE);
		int endY = Math.min(tiles[plane][0].length, startY + POH_ROOM_SIZE);

		List<TileObject> found = new ArrayList<>();
		Set<TileObject> seen = new HashSet<>();
		for (int x = startX; x < endX; x++)
		{
			for (int y = startY; y < endY; y++)
			{
				forEachTileObject(tiles[plane][x][y], obj ->
				{
					if (ids.contains(obj.getId()) && seen.add(obj))
					{
						found.add(obj);
					}
				});
			}
		}
		return found;
	}

	private static void forEachTileObject(Tile tile, Consumer<TileObject> visitor)
	{
		if (tile == null)
		{
			return;
		}
		for (GameObject go : tile.getGameObjects())
		{
			if (go != null)
			{
				visitor.accept(go);
			}
		}
		if (tile.getWallObject() != null)
		{
			visitor.accept(tile.getWallObject());
		}
		if (tile.getDecorativeObject() != null)
		{
			visitor.accept(tile.getDecorativeObject());
		}
		if (tile.getGroundObject() != null)
		{
			visitor.accept(tile.getGroundObject());
		}
	}

	private static void collectRenderables(TileObject tileObject, List<Renderable> out)
	{
		if (tileObject instanceof GameObject)
		{
			addIfNonNull(((GameObject) tileObject).getRenderable(), out);
		}
		else if (tileObject instanceof WallObject)
		{
			WallObject w = (WallObject) tileObject;
			addIfNonNull(w.getRenderable1(), out);
			addIfNonNull(w.getRenderable2(), out);
		}
		else if (tileObject instanceof DecorativeObject)
		{
			DecorativeObject d = (DecorativeObject) tileObject;
			addIfNonNull(d.getRenderable(), out);
			addIfNonNull(d.getRenderable2(), out);
		}
		else if (tileObject instanceof GroundObject)
		{
			addIfNonNull(((GroundObject) tileObject).getRenderable(), out);
		}
	}

	private static void addIfNonNull(Renderable renderable, List<Renderable> out)
	{
		if (renderable != null)
		{
			out.add(renderable);
		}
	}

	private static LocalPoint resolveLocalPoint(TileObject tileObject)
	{
		LocalPoint lp = tileObject.getLocalLocation();
		if (tileObject instanceof DecorativeObject)
		{
			DecorativeObject deco = (DecorativeObject) tileObject;
			return new LocalPoint(lp.getX() + deco.getXOffset(), lp.getY() + deco.getYOffset());
		}
		return lp;
	}

	private void spawnAndTrack(
		PohFurniture furniture,
		TileObject target,
		boolean cornerWall,
		int orientation,
		List<ActivePreview.GhostInstance> ghosts,
		List<Renderable> hidden)
	{
		RuneLiteObject rlo = previewRenderer.spawnGhost(
			furniture, target.getId(), cornerWall, resolveLocalPoint(target), target.getPlane(), orientation);
		if (rlo != null)
		{
			ghosts.add(new ActivePreview.GhostInstance(target.getId(), cornerWall, rlo));
			collectRenderables(target, hidden);
		}
	}

	private static boolean isLCornerWall(TileObject tileObject)
	{
		if (!(tileObject instanceof WallObject))
		{
			return false;
		}
		WallObject wall = (WallObject) tileObject;
		return (wall.getConfig() & 0x1F) == 2 || wall.getOrientationB() != 0;
	}

	private static int wallBitToJau(int bit)
	{
		switch (bit)
		{
			case 1: return 0;
			case 2: return 512;
			case 4: return 1024;
			default: return 1536;
		}
	}

	private static boolean isCornerWall(TileObject tileObject)
	{
		if (!(tileObject instanceof WallObject))
		{
			return false;
		}
		WallObject wall = (WallObject) tileObject;
		int wallType = wall.getConfig() & 0x1F;
		return wallType == 2 || wallType == 3 || wall.getOrientationB() != 0;
	}

	private static int resolveOrientation(TileObject tileObject)
	{
		if (tileObject instanceof GameObject)
		{
			return ((GameObject) tileObject).getOrientation();
		}
		if (tileObject instanceof WallObject)
		{
			WallObject wall = (WallObject) tileObject;
			int wallType = wall.getConfig() & 0x1F;
			if (wallType == 2 || wall.getOrientationB() != 0)
			{
				int mask = wall.getOrientationA() | wall.getOrientationB();
				switch (mask)
				{
					case 1 | 2: return 512;
					case 2 | 4: return 1024;
					case 4 | 8: return 1536;
					case 1 | 8: return 0;
					default: break;
				}
			}
			switch (wall.getOrientationA())
			{
				case 1: return 0;
				case 2: return 512;
				case 4: return 1024;
				default: return 1536;
			}
		}
		if (tileObject instanceof GroundObject)
		{
			return ((((GroundObject) tileObject).getConfig() >> 6) & 3) * 512;
		}
		if (tileObject instanceof DecorativeObject)
		{
			return ((((DecorativeObject) tileObject).getConfig() >> 6) & 3) * 512;
		}
		return 0;
	}
}
