package com.pohplanner.ui;

import com.pohplanner.preview.HotspotKey;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.QuantityFormatter;

/**
 * Sidebar panel showing the aggregated shopping list, collapsible furniture cards,
 * visibility toggles, and total GP cost.
 */
public class PohPlannerPanel extends PluginPanel
{
	private static final Color GOLD_COLOR = new Color(255, 200, 60);
	private static final Color DIM_COLOR = new Color(130, 130, 130);

	private final Consumer<HotspotKey> onToggleVisibility;
	private final Consumer<HotspotKey> onRemovePreview;
	private final Runnable onClearAll;

	private final ImageIcon eyeOpenIcon = createEyeIcon(true);
	private final ImageIcon eyeClosedIcon = createEyeIcon(false);

	private final JLabel totalCostLabel = styledLabel("0 gp", FontManager.getRunescapeBoldFont(), GOLD_COLOR);
	private final JLabel itemCountLabel = styledLabel("0 items", FontManager.getRunescapeSmallFont(), ColorScheme.LIGHT_GRAY_COLOR);
	private final JButton clearAllButton = new JButton("Clear All");
	private final JPanel bodyPanel = new JPanel(new BorderLayout(0, 6));

	private final Set<HotspotKey> expandedKeys = new HashSet<>();
	private boolean shoppingListExpanded = true;
	private Collection<PreviewSummary> lastSummaries = Collections.emptyList();

	public PohPlannerPanel(
		Consumer<HotspotKey> onToggleVisibility,
		Consumer<HotspotKey> onRemovePreview,
		Runnable onClearAll)
	{
		super(false);
		this.onToggleVisibility = onToggleVisibility;
		this.onRemovePreview = onRemovePreview;
		this.onClearAll = onClearAll;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		add(buildHeader(), BorderLayout.NORTH);

		bodyPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);
		bodyPanel.setBorder(new EmptyBorder(6, 6, 6, 6));
		add(bodyPanel, BorderLayout.CENTER);

		renderEmptyState();
	}

	private JPanel buildHeader()
	{
		JPanel header = new JPanel(new BorderLayout(0, 4));
		header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		header.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.MEDIUM_GRAY_COLOR),
			new EmptyBorder(8, 8, 8, 8)));

		JPanel topRow = new JPanel(new BorderLayout());
		topRow.setOpaque(false);
		topRow.add(styledLabel("POH Planner", FontManager.getRunescapeBoldFont(), Color.WHITE), BorderLayout.WEST);

		clearAllButton.setFocusable(false);
		clearAllButton.setEnabled(false);
		clearAllButton.setMargin(new Insets(2, 6, 2, 6));
		clearAllButton.addActionListener(e -> onClearAll.run());
		topRow.add(clearAllButton, BorderLayout.EAST);

		JPanel summaryRow = new JPanel(new BorderLayout());
		summaryRow.setOpaque(false);
		summaryRow.add(itemCountLabel, BorderLayout.WEST);
		totalCostLabel.setHorizontalAlignment(SwingConstants.RIGHT);
		summaryRow.add(totalCostLabel, BorderLayout.EAST);

		header.add(topRow, BorderLayout.NORTH);
		header.add(summaryRow, BorderLayout.SOUTH);
		return header;
	}

	/**
	 * Rebuilds the sidebar UI from pre-computed {@link PreviewSummary} snapshots on the Swing EDT.
	 */
	public void updatePreviews(Collection<PreviewSummary> summaries)
	{
		lastSummaries = summaries != null ? summaries : Collections.emptyList();
		rebuildUi();
	}

	private void rebuildUi()
	{
		bodyPanel.removeAll();
		if (lastSummaries.isEmpty())
		{
			itemCountLabel.setText("0 items");
			totalCostLabel.setText("0 gp");
			clearAllButton.setEnabled(false);
			renderEmptyState();
			revalidate();
			repaint();
			return;
		}

		clearAllButton.setEnabled(true);
		Map<Integer, AggregatedMaterial> shoppingList = new LinkedHashMap<>();
		long grandTotal = 0L;
		int visibleCount = 0;

		for (PreviewSummary summary : lastSummaries)
		{
			if (!summary.isVisible())
			{
				continue;
			}
			visibleCount++;
			grandTotal += summary.getItemTotalCost();
			for (PreviewSummary.MaterialLine mat : summary.getMaterials())
			{
				AggregatedMaterial agg = shoppingList.get(mat.getItemId());
				if (agg == null)
				{
					shoppingList.put(mat.getItemId(), new AggregatedMaterial(
						mat.getItemId(), mat.getName(), mat.getQuantity(), mat.getUnitPrice(), mat.getIcon()));
				}
				else
				{
					agg.quantity += mat.getQuantity();
				}
			}
		}

		itemCountLabel.setText(visibleCount + "/" + lastSummaries.size() + " active");
		totalCostLabel.setText(QuantityFormatter.formatNumber(grandTotal) + " gp");

		if (!shoppingList.isEmpty())
		{
			JPanel shoppingSection = new JPanel(new BorderLayout(0, 4));
			shoppingSection.setOpaque(false);
			shoppingSection.add(createCollapsibleHeader(
				(shoppingListExpanded ? "\u25BC " : "\u25B6 ") + "Shopping List",
				() ->
				{
					shoppingListExpanded = !shoppingListExpanded;
					rebuildUi();
				}), BorderLayout.NORTH);
			if (shoppingListExpanded)
			{
				shoppingSection.add(buildShoppingListCard(shoppingList.values()), BorderLayout.CENTER);
			}
			bodyPanel.add(shoppingSection, BorderLayout.NORTH);
		}

		JPanel previewSection = new JPanel(new BorderLayout(0, 4));
		previewSection.setOpaque(false);
		previewSection.add(
			styledLabel("Previewed Furniture", FontManager.getRunescapeSmallFont().deriveFont(Font.BOLD), ColorScheme.LIGHT_GRAY_COLOR),
			BorderLayout.NORTH);

		JPanel listContainer = new JPanel();
		listContainer.setLayout(new BoxLayout(listContainer, BoxLayout.Y_AXIS));
		listContainer.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		int idx = 0;
		for (PreviewSummary summary : lastSummaries)
		{
			listContainer.add(buildPreviewCard(summary, ++idx == lastSummaries.size()));
		}

		JPanel listWrapper = new JPanel(new BorderLayout());
		listWrapper.setBackground(ColorScheme.DARK_GRAY_COLOR);
		listWrapper.add(listContainer, BorderLayout.NORTH);

		JScrollPane scroll = new JScrollPane(listWrapper);
		scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(null);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		previewSection.add(scroll, BorderLayout.CENTER);

		bodyPanel.add(previewSection, BorderLayout.CENTER);
		revalidate();
		repaint();
	}

	private void renderEmptyState()
	{
		JLabel empty = new JLabel(
			"<html><div style='text-align:center;color:#999999;width:155px;'>"
				+ "Enter your POH in <b>Building Mode</b> and right-click any open hotspot "
				+ "to <b>Preview</b> furniture in 3D.</div></html>");
		empty.setHorizontalAlignment(SwingConstants.CENTER);
		empty.setBorder(new EmptyBorder(24, 6, 8, 6));
		bodyPanel.add(empty, BorderLayout.NORTH);
	}

	private JPanel buildShoppingListCard(Collection<AggregatedMaterial> materials)
	{
		JPanel card = new JPanel(new GridBagLayout());
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(4, 6, 4, 6));

		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridy = 0;
		gbc.fill = GridBagConstraints.HORIZONTAL;

		for (AggregatedMaterial mat : materials)
		{
			gbc.gridx = 0;
			gbc.weightx = 0;
			gbc.insets = new Insets(1, 0, 1, 4);
			JLabel iconLabel = new JLabel("", SwingConstants.CENTER);
			iconLabel.setPreferredSize(new Dimension(36, 32));
			iconLabel.setMinimumSize(new Dimension(36, 32));
			if (mat.icon != null)
			{
				mat.icon.addTo(iconLabel);
			}
			card.add(iconLabel, gbc);

			gbc.gridx = 1;
			gbc.weightx = 1.0;
			JLabel nameLabel = styledLabel(mat.quantity + "x " + mat.name, FontManager.getRunescapeSmallFont(), Color.WHITE);
			nameLabel.setMinimumSize(new Dimension(10, 16));
			card.add(nameLabel, gbc);

			gbc.gridx = 2;
			gbc.weightx = 0;
			gbc.insets = new Insets(1, 4, 1, 0);
			long total = mat.unitPrice * mat.quantity;
			JLabel priceLabel = styledLabel(QuantityFormatter.quantityToStackSize(total), FontManager.getRunescapeSmallFont(), GOLD_COLOR);
			priceLabel.setHorizontalAlignment(SwingConstants.RIGHT);
			priceLabel.setToolTipText(QuantityFormatter.formatNumber(total) + " gp");
			card.add(priceLabel, gbc);

			gbc.gridy++;
		}
		return card;
	}

	private JPanel buildPreviewCard(PreviewSummary summary, boolean isLast)
	{
		boolean expanded = expandedKeys.contains(summary.getKey());
		boolean visible = summary.isVisible();

		JPanel card = new JPanel(new BorderLayout(0, 3));
		card.setOpaque(false);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, isLast ? 0 : 1, 0, ColorScheme.DARK_GRAY_COLOR),
			new EmptyBorder(5, 6, 5, 6)));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		JPanel headerRow = new JPanel(new BorderLayout(4, 0));
		headerRow.setOpaque(false);

		String chevron = expanded ? "\u25BC " : "\u25B6 ";
		String sub = (summary.getRoomName() != null ? summary.getRoomName() + " \u2022 " : "")
			+ summary.getHotspotName() + " \u2022 "
			+ QuantityFormatter.quantityToStackSize(summary.getItemTotalCost()) + " gp";

		JLabel title = new JLabel(
			"<html><div style='width:124px;'><b>" + chevron + summary.getFurnitureName() + "</b><br>"
				+ "<span style='color:#999999;font-size:9px;'>" + sub + "</span></div></html>");
		title.setForeground(visible ? Color.WHITE : DIM_COLOR);
		title.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		title.setToolTipText("Click to " + (expanded ? "collapse" : "expand") + " ingredients");
		title.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (!expandedKeys.remove(summary.getKey()))
				{
					expandedKeys.add(summary.getKey());
				}
				rebuildUi();
			}
		});
		headerRow.add(title, BorderLayout.CENTER);

		JPanel actions = new JPanel();
		actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
		actions.setOpaque(false);

		JButton eyeBtn = compactButton(null, visible ? eyeOpenIcon : eyeClosedIcon,
			visible ? "Hide 3D preview" : "Show 3D preview", new Insets(2, 4, 2, 4));
		eyeBtn.addActionListener(e -> onToggleVisibility.accept(summary.getKey()));
		actions.add(eyeBtn);
		actions.add(Box.createHorizontalStrut(3));

		JButton removeBtn = compactButton("X", null, "Delete preview", new Insets(2, 5, 2, 5));
		removeBtn.setFont(FontManager.getRunescapeSmallFont().deriveFont(Font.BOLD));
		removeBtn.setForeground(new Color(220, 90, 90));
		removeBtn.addActionListener(e -> onRemovePreview.accept(summary.getKey()));
		actions.add(removeBtn);

		headerRow.add(actions, BorderLayout.EAST);
		card.add(headerRow, BorderLayout.NORTH);

		if (expanded)
		{
			JPanel matsPanel = new JPanel();
			matsPanel.setLayout(new BoxLayout(matsPanel, BoxLayout.Y_AXIS));
			matsPanel.setOpaque(false);
			matsPanel.setBorder(new EmptyBorder(4, 4, 0, 0));

			for (PreviewSummary.MaterialLine mat : summary.getMaterials())
			{
				long lineTotal = mat.getUnitPrice() * mat.getQuantity();
				matsPanel.add(styledLabel(
					mat.getQuantity() + "x " + mat.getName() + " (" + QuantityFormatter.quantityToStackSize(lineTotal) + " gp)",
					FontManager.getRunescapeSmallFont(),
					visible ? ColorScheme.LIGHT_GRAY_COLOR : DIM_COLOR));
			}

			JLabel costFooter = styledLabel(
				"Total: " + QuantityFormatter.formatNumber(summary.getItemTotalCost()) + " gp",
				FontManager.getRunescapeSmallFont().deriveFont(Font.BOLD),
				visible ? GOLD_COLOR : DIM_COLOR);
			costFooter.setBorder(new EmptyBorder(3, 0, 0, 0));
			matsPanel.add(costFooter);
			card.add(matsPanel, BorderLayout.CENTER);
		}

		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private static JLabel styledLabel(String text, Font font, Color color)
	{
		JLabel label = new JLabel(text);
		label.setFont(font);
		label.setForeground(color);
		return label;
	}

	private static JLabel createCollapsibleHeader(String text, Runnable onClick)
	{
		JLabel label = styledLabel(text, FontManager.getRunescapeSmallFont().deriveFont(Font.BOLD), ColorScheme.LIGHT_GRAY_COLOR);
		label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		label.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}
		});
		return label;
	}

	private static JButton compactButton(String text, ImageIcon icon, String tooltip, Insets margin)
	{
		JButton btn = icon != null ? new JButton(icon) : new JButton(text);
		btn.setFocusable(false);
		btn.setMargin(margin);
		btn.setToolTipText(tooltip);
		return btn;
	}

	private static ImageIcon createEyeIcon(boolean open)
	{
		BufferedImage img = new BufferedImage(14, 12, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(open ? Color.WHITE : DIM_COLOR);
		g.setStroke(new BasicStroke(1.3f));
		g.drawArc(1, 2, 12, 8, 0, 180);
		g.drawArc(1, 2, 12, 8, 180, 180);
		g.fillOval(5, 4, 4, 4);
		if (!open)
		{
			g.setColor(new Color(220, 90, 90));
			g.drawLine(2, 10, 12, 2);
		}
		g.dispose();
		return new ImageIcon(img);
	}

	private static final class AggregatedMaterial
	{
		final int itemId;
		final String name;
		int quantity;
		final long unitPrice;
		final AsyncBufferedImage icon;

		AggregatedMaterial(int itemId, String name, int quantity, long unitPrice, AsyncBufferedImage icon)
		{
			this.itemId = itemId;
			this.name = name;
			this.quantity = quantity;
			this.unitPrice = unitPrice;
			this.icon = icon;
		}
	}
}
