package game.engine.dataloader;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import game.engine.exceptions.InvalidCSVFormat;
import game.engine.titans.TitanRegistry;
import game.engine.weapons.WeaponRegistry;

public class DataLoader
{
	private static final String TITANS_FILE_NAME = "titans.csv";
	private static final String WEAPONS_FILE_NAME = "weapons.csv";

	public static HashMap<Integer, TitanRegistry> readTitanRegistry() throws IOException
	{
		HashMap<Integer, TitanRegistry> titanRegistryMap = new HashMap<>();

		BufferedReader br = open(TITANS_FILE_NAME);

		while (br.ready())
		{
			String nextLine = br.readLine();
			String[] data = nextLine.split(",");

			if (data.length != 7)
			{
				throw new InvalidCSVFormat(nextLine);
			}

			TitanRegistry reg = new TitanRegistry(Integer.parseInt(data[0]), Integer.parseInt(data[1]),
					Integer.parseInt(data[2]), Integer.parseInt(data[3]), Integer.parseInt(data[4]),
					Integer.parseInt(data[5]), Integer.parseInt(data[6]));

			titanRegistryMap.put(reg.getCode(), reg);
		}

		br.close();

		return titanRegistryMap;
	}

	public static HashMap<Integer, WeaponRegistry> readWeaponRegistry() throws IOException
	{
		HashMap<Integer, WeaponRegistry> weaponRegistryMap = new HashMap<>();

		BufferedReader br = open(WEAPONS_FILE_NAME);

		while (br.ready())
		{
			String nextLine = br.readLine();
			String[] data = nextLine.split(",");

			WeaponRegistry reg;

			if (data.length != 6 && data.length != 4)
			{
				throw new InvalidCSVFormat(nextLine);
			}

			if (data.length == 6)
			{
				reg = new WeaponRegistry(Integer.parseInt(data[0]), Integer.parseInt(data[1]),
						Integer.parseInt(data[2]), data[3], Integer.parseInt(data[4]), Integer.parseInt(data[5]));
			} else
			{
				reg = new WeaponRegistry(Integer.parseInt(data[0]), Integer.parseInt(data[1]),
						Integer.parseInt(data[2]), data[3]);
			}

			weaponRegistryMap.put(reg.getCode(), reg);
		}

		br.close();

		return weaponRegistryMap;
	}

	/**
	 * Opens a data file from the working directory, falling back to the copy
	 * bundled on the classpath so the game also runs from a packaged jar.
	 */
	private static BufferedReader open(String fileName) throws IOException
	{
		File file = new File(fileName);
		if (file.exists())
		{
			return new BufferedReader(new FileReader(file));
		}
		try (InputStream in = DataLoader.class.getResourceAsStream("/" + fileName))
		{
			if (in == null)
			{
				throw new FileNotFoundException(fileName);
			}
			byte[] bytes = in.readAllBytes();
			return new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
		}
	}
}
