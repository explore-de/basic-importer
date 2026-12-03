package de.explore.importer.service;

import de.explore.importer.model.BomItem;
import de.explore.importer.model.BomNode;
import de.explore.importer.model.RequirementRow;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.BadRequestException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@ApplicationScoped
public class CsvService
{
	public List<BomNode> parseCSV(byte[] csvData)
	{
		try (
			ByteArrayInputStream bais = new ByteArrayInputStream(csvData);
			InputStreamReader isr = new InputStreamReader(bais, StandardCharsets.UTF_8))
		{
			CSVFormat format = CSVFormat.DEFAULT.builder()
				.setHeader("Level", "Part ID", "Component", "Description", "Quantity", "Material", "Supplier", "Unit Cost", "Total Cost", "3D Modell")
				.setSkipHeaderRecord(true)
				.setDelimiter(',')
				.get();

			Iterable<CSVRecord> records = format.parse(isr);

			List<BomNode> roots = new ArrayList<>();
			Deque<BomNode> stack = new ArrayDeque<>();

			for (CSVRecord csvRecord : records)
			{
				BomNode node = toBomNode(csvRecord);
				int level = node.getItem().getLevel();

				while (!stack.isEmpty() && stack.getFirst().getItem().getLevel() >= level)
				{
					stack.removeFirst();
				}

				if (stack.isEmpty())
				{
					// No parent node found → this node is a root
					roots.add(node);
				}
				else
				{
					// Add the node as a child of the current top node
					stack.getFirst().addChild(node);
				}

				// Push the current node onto the stack
				stack.addFirst(node);
			}

			return roots;
		}
		catch (IOException | IllegalArgumentException e)
		{
			throw new BadRequestException("The CSV file could not be read: " + e.getMessage(), e);
		}
	}

	/**
	 * Reads a requirements CSV with the columns {@code ID,Title,Description}.
	 */
	public List<RequirementRow> parseRequirements(byte[] csvData)
	{
		try (Reader reader = new InputStreamReader(new ByteArrayInputStream(csvData), StandardCharsets.UTF_8))
		{
			CSVFormat format = CSVFormat.DEFAULT.builder()
				.setHeader("ID", "Title", "Description")
				.setSkipHeaderRecord(true)
				.get();

			List<RequirementRow> rows = new ArrayList<>();
			Set<String> ids = new HashSet<>();
			for (CSVRecord csvRecord : format.parse(reader))
			{
				String id = csvRecord.get("ID").trim();
				if (id.isEmpty())
				{
					throw new BadRequestException("Requirement in CSV line " + csvRecord.getRecordNumber() + " has no ID");
				}
				if (!ids.add(id))
				{
					throw new BadRequestException("Requirement ID " + id + " appears more than once");
				}
				rows.add(new RequirementRow(id, csvRecord.get("Title"), csvRecord.get("Description")));
			}
			return rows;
		}
		catch (IOException | IllegalArgumentException e)
		{
			throw new BadRequestException("The requirements CSV file could not be read: " + e.getMessage(), e);
		}
	}

	private static BomNode toBomNode(CSVRecord csvRecord)
	{
		try
		{
			int level = Integer.parseInt(csvRecord.get("Level"));
			String partId = csvRecord.get("Part ID");
			String component = csvRecord.get("Component");
			String description = csvRecord.get("Description");
			String quantity = csvRecord.get("Quantity");
			String material = csvRecord.get("Material");
			String supplier = csvRecord.get("Supplier");
			String unitCost = csvRecord.get("Unit Cost");
			String totalCost = csvRecord.get("Total Cost");
			String model3D = csvRecord.get("3D Modell");

			BomItem item = new BomItem(level, partId, component, description, Integer.parseInt(quantity), material, supplier, Double.parseDouble(unitCost), Double.parseDouble(totalCost), model3D);
			return new BomNode(item);
		}
		catch (NumberFormatException e)
		{
			throw new BadRequestException("Invalid number in CSV line " + csvRecord.getRecordNumber() + ": " + e.getMessage(), e);
		}
	}
}
