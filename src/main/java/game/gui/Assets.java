package game.gui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

import game.engine.BattlePhase;
import game.engine.titans.AbnormalTitan;
import game.engine.titans.ArmoredTitan;
import game.engine.titans.ColossalTitan;
import game.engine.titans.Titan;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

/**
 * The pre-rendered art: titan sprite sheets, wall states, weapons, the title
 * backdrop and lane backgrounds. Built by tools/blender/build_assets.py and
 * loaded once at start-up.
 */
final class Assets
{
	static final int PURE = 0, ABNORMAL = 1, ARMORED = 2, COLOSSAL = 3;
	static final String[] TITAN_NAMES = { "pure", "abnormal", "armored", "colossal" };
	static final int IDLE = 0, WALK = 1, ATTACK = 2, DEATH = 3;
	private static final String[] ANIMS = { "idle", "walk", "attack", "death" };

	/** Frames of one titan type, plus white silhouettes of each frame for hit flashes. */
	static final class TitanSprites
	{
		final Image[][] frames = new Image[4][];
		final Image[][] flash = new Image[4][];
		double anchorX;
		double anchorY;
		double height;
		int cell;
	}

	/** A wall sprite and where its ground line and outer face sit, in sprite pixels. */
	static final class WallSprite
	{
		Image image;
		Image flash;
		double ground;
		double top;
		double left;
		double right;
	}

	final TitanSprites[] titans = new TitanSprites[4];
	final WallSprite[] walls = new WallSprite[4];
	final Image[] weapons = new Image[4];
	final Map<BattlePhase, Image> lanes = new EnumMap<>(BattlePhase.class);
	final Image menu;
	final double menuWallBase;
	final Image wood;
	final Image stone;

	private static Assets instance;

	static synchronized Assets get()
	{
		if (instance == null)
		{
			instance = new Assets();
		}
		return instance;
	}

	private Assets()
	{
		Object titanMeta = json("titans/titans.json");
		for (int k = 0; k < 4; k++)
		{
			titans[k] = loadTitan(TITAN_NAMES[k], ((Map<?, ?>) titanMeta).get(TITAN_NAMES[k]));
		}
		Object wallMeta = json("wall/wall.json");
		for (int s = 0; s < 4; s++)
		{
			WallSprite w = new WallSprite();
			w.image = image("wall/wall_" + s + ".png");
			Object m = ((Map<?, ?>) wallMeta).get("wall_" + s);
			w.ground = Json.num(m, "ground");
			w.top = Json.num(m, "top");
			measureWall(w);
			w.flash = silhouette(w.image, 0xD2482C);
			walls[s] = w;
		}
		for (int c = 0; c < 4; c++)
		{
			weapons[c] = image("weapons/weapon_" + (c + 1) + ".png");
		}
		lanes.put(BattlePhase.EARLY, image("lanes/lane_early.jpg"));
		lanes.put(BattlePhase.INTENSE, image("lanes/lane_intense.jpg"));
		lanes.put(BattlePhase.GRUMBLING, image("lanes/lane_grumbling.jpg"));
		menu = image("backdrop/menu.jpg");
		menuWallBase = Json.num(json("backdrop/menu.json"), "wallBase");
		wood = image("ui/wood.jpg");
		stone = image("ui/stone.jpg");
	}

	static int kindOf(Titan t)
	{
		if (t instanceof ColossalTitan)
		{
			return COLOSSAL;
		}
		if (t instanceof ArmoredTitan)
		{
			return ARMORED;
		}
		if (t instanceof AbnormalTitan)
		{
			return ABNORMAL;
		}
		return PURE;
	}

	/** On-screen height of each titan type as a fraction of the lane height. */
	static double heightFactor(int kind)
	{
		switch (kind)
		{
		case ABNORMAL:
			return 0.50;
		case ARMORED:
			return 0.50;
		case COLOSSAL:
			return 0.86;
		default:
			return 0.46;
		}
	}

	private TitanSprites loadTitan(String name, Object meta)
	{
		TitanSprites t = new TitanSprites();
		Image sheet = image("titans/" + name + ".png");
		t.cell = (int) Json.num(meta, "cell");
		t.anchorX = Json.num(meta, "anchor", 0);
		t.anchorY = Json.num(meta, "anchor", 1);
		t.height = Json.num(meta, "height");
		Map<String, Object> anims = Json.obj(meta, "animations");
		PixelReader reader = sheet.getPixelReader();
		for (int a = 0; a < ANIMS.length; a++)
		{
			Object anim = anims.get(ANIMS[a]);
			int row = (int) Json.num(anim, "row");
			int count = (int) Json.num(anim, "frames");
			t.frames[a] = new Image[count];
			t.flash[a] = new Image[count];
			for (int f = 0; f < count; f++)
			{
				WritableImage frame = new WritableImage(reader, f * t.cell, row * t.cell, t.cell, t.cell);
				t.frames[a][f] = frame;
				t.flash[a][f] = silhouette(frame, 0xFFF4E6);
			}
		}
		return t;
	}

	private static Image silhouette(Image src, int rgb)
	{
		int w = (int) src.getWidth();
		int h = (int) src.getHeight();
		WritableImage out = new WritableImage(w, h);
		PixelReader r = src.getPixelReader();
		PixelWriter pw = out.getPixelWriter();
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				int a = r.getArgb(x, y) >>> 24;
				pw.setArgb(x, y, (a << 24) | rgb);
			}
		}
		return out;
	}

	/** Finds the wall's left edge and its outer face near the ground from the sprite's alpha. */
	private static void measureWall(WallSprite w)
	{
		PixelReader r = w.image.getPixelReader();
		int width = (int) w.image.getWidth();
		int y0 = (int) Math.max(0, w.ground - (w.ground - w.top) * 0.3);
		int y1 = (int) Math.min(w.image.getHeight() - 1, w.ground - 4);
		int left = width;
		int right = 0;
		for (int y = y0; y <= y1; y++)
		{
			for (int x = 0; x < width; x++)
			{
				if ((r.getArgb(x, y) >>> 24) > 128)
				{
					left = Math.min(left, x);
					right = Math.max(right, x);
				}
			}
		}
		w.left = left;
		w.right = right;
	}

	private static Image image(String path)
	{
		InputStream in = Assets.class.getResourceAsStream("assets/" + path);
		if (in == null)
		{
			throw new IllegalStateException("Missing asset: " + path);
		}
		return new Image(in);
	}

	private static Object json(String path)
	{
		try (InputStream in = Assets.class.getResourceAsStream("assets/" + path))
		{
			if (in == null)
			{
				throw new IllegalStateException("Missing asset: " + path);
			}
			return Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		catch (IOException e)
		{
			throw new IllegalStateException("Could not read asset " + path, e);
		}
	}
}
