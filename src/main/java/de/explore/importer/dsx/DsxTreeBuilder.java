package de.explore.importer.dsx;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.explore.ads.avro.generated.AvroSyncObject;
import de.explore.ads.avro.generated.AvroTree;
import de.explore.ads.avro.generated.AvroTreeWrapper;
import de.explore.importer.model.BomItem;
import de.explore.importer.model.BomNode;

/**
 * Builds the tree DSX imports from the BOM:
 *
 * <pre>
 * digital thread (900110)       displayName = project name
 * └─ thread node (900120)       one per CSV row, named after the component
 *    ├─ part (900210)           number = Part ID, shared across all threads
 *    └─ thread node ...         the rows of the next level
 * </pre>
 *
 * DSX has no attribute schema: every attribute is a plain string. What belongs
 * to the use of a component in this tree (quantity) goes onto the node, what
 * belongs to the component everywhere (description, supplier, the CAD file)
 * goes onto the part.
 */
public final class DsxTreeBuilder
{
	static final long DIGITAL_THREAD = 900_110L;
	static final long THREAD_NODE = 900_120L;
	static final long PART = 900_210L;

	private DsxTreeBuilder()
	{
	}

	/**
	 * @param cadFolder
	 *            where the CAD files lie in the file service,
	 *            {@code <bucket>/<folder>}; a file name becomes the URN
	 *            {@code <cadFolder>/<file name>} the 3D viewer loads
	 */
	public static AvroTreeWrapper build(List<BomNode> roots, String threadKey, String displayName, String cadFolder)
	{
		AvroSyncObject thread = AvroSyncObject.newBuilder()
			.setId(threadKey)
			.setName(threadKey)
			.setType(DIGITAL_THREAD)
			.setAttributes(new HashMap<>(Map.of("displayName", displayName)))
			.setChildren(nodes(roots, "", cadFolder))
			.build();
		AvroTree tree = AvroTree.newBuilder().setUniqueId(0).setSyncObjects(new ArrayList<>(List.of(thread))).build();
		return AvroTreeWrapper.newBuilder().setTrees(new ArrayList<>(List.of(tree))).setReferences(new ArrayList<>()).build();
	}

	/**
	 * DSX identifies a node by its name below its parent, so siblings must have
	 * distinct names: a second "Tür" becomes "Tür #2".
	 */
	private static List<AvroSyncObject> nodes(List<BomNode> bomNodes, String parentPath, String cadFolder)
	{
		List<AvroSyncObject> nodes = new ArrayList<>();
		Map<String, Integer> seen = new HashMap<>();
		for (BomNode bomNode : bomNodes)
		{
			BomItem item = bomNode.getItem();
			String base = name(item);
			int occurrence = seen.merge(base, 1, Integer::sum);
			String name = occurrence == 1 ? base : base + " #" + occurrence;
			String path = parentPath + "/" + name;

			List<AvroSyncObject> children = new ArrayList<>(nodes(bomNode.getChildren(), path, cadFolder));
			children.add(part(item, path, cadFolder));

			Map<String, Object> attributes = new HashMap<>();
			attributes.put("quantity", String.valueOf(item.getQuantity()));
			nodes.add(AvroSyncObject.newBuilder()
				.setId(path)
				.setName(name)
				.setType(THREAD_NODE)
				.setAttributes(attributes)
				.setChildren(children)
				.build());
		}
		return nodes;
	}

	/**
	 * The CSV has no version column, so a part is identified by its number
	 * alone.
	 */
	private static AvroSyncObject part(BomItem item, String path, String cadFolder)
	{
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("number", item.getPartId());
		put(attributes, "description", item.getDescription());
		put(attributes, "material", item.getMaterial());
		put(attributes, "supplier", item.getSupplier());
		attributes.put("unitCost", BigDecimal.valueOf(item.getUnitCost()).stripTrailingZeros().toPlainString());
		String file = item.getModel3D();
		if (file != null && !file.isBlank())
		{
			attributes.put("filename", file.trim());
			attributes.put("fileUrn", cadFolder + "/" + file.trim());
		}
		return AvroSyncObject.newBuilder()
			.setId(path + "#part")
			.setName(item.getPartId())
			.setType(PART)
			.setAttributes(attributes)
			.build();
	}

	/**
	 * '/' separates the path of the import and cannot be part of a name.
	 */
	private static String name(BomItem item)
	{
		String component = item.getComponent();
		String name = component == null || component.isBlank() ? item.getPartId() : component;
		return name.trim().replace('/', '-');
	}

	/** DSX stores no empty attributes. */
	private static void put(Map<String, Object> attributes, String name, String value)
	{
		if (value != null && !value.isBlank())
		{
			attributes.put(name, value.trim());
		}
	}
}
