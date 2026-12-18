package game.gui;

import java.util.List;

import game.engine.BattlePhase;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/** Palette and type for the whole game: a stone wall at dusk under siege. */
public final class Theme
{
	public static final Color INK = Color.web("#17110C");
	public static final Color NIGHT = Color.web("#221A12");
	public static final Color PANEL = Color.web("#2A2017");
	public static final Color LINE = Color.web("#4A3B2A");
	public static final Color MUTED = Color.web("#B3A283");

	public static final Color HORIZON = Color.web("#6B4A3A");
	public static final Color EMBER = Color.web("#D9824B");

	public static final Color STONE = Color.web("#8C8577");
	public static final Color STONE_DARK = Color.web("#5A554C");
	public static final Color STONE_LIGHT = Color.web("#ABA494");
	public static final Color GROUND = Color.web("#3A3329");
	public static final Color GROUND_DARK = Color.web("#221E19");

	public static final Color PARCHMENT = Color.web("#E9DFC8");
	public static final Color BRASS = Color.web("#C8A24A");
	public static final Color RUST = Color.web("#B3412E");
	public static final Color MOSS = Color.web("#6E8A5A");

	public static final String DISPLAY = pick("Palatino Linotype", "Book Antiqua", "Palatino", "Georgia", "Constantia",
			"DejaVu Serif", "Liberation Serif", "Serif");
	public static final String BODY = pick("Palatino Linotype", "Book Antiqua", "Palatino", "Georgia",
			"DejaVu Serif", "Liberation Serif", "Serif");

	/** Player-facing weapon names, indexed by TurnReport's weapon types (the course CSV uses other names). */
	public static final String[] WEAPON_NAMES = { "Piercing cannon", "Sniper cannon", "Volley spread cannon",
			"Wall trap" };

	private Theme()
	{
	}

	private static String pick(String... names)
	{
		List<String> installed = Font.getFamilies();
		for (String name : names)
		{
			if (installed.contains(name))
			{
				return name;
			}
		}
		return names[names.length - 1];
	}

	public static Font display(double size)
	{
		return Font.font(DISPLAY, FontWeight.BOLD, size);
	}

	public static Font displayRegular(double size)
	{
		return Font.font(DISPLAY, FontWeight.NORMAL, size);
	}

	public static Font body(double size)
	{
		return Font.font(BODY, FontWeight.NORMAL, size);
	}

	public static Font bodyBold(double size)
	{
		return Font.font(BODY, FontWeight.BOLD, size);
	}

	/** Rust when nearly gone, brass in the middle, moss when healthy. */
	public static Color health(double fraction)
	{
		double f = Math.max(0, Math.min(1, fraction));
		return f < 0.5 ? RUST.interpolate(BRASS, f / 0.5) : BRASS.interpolate(MOSS, (f - 0.5) / 0.5);
	}

	/** The sky darkens toward red as the battle escalates. */
	public static Color skyTop(BattlePhase phase)
	{
		switch (phase == null ? BattlePhase.EARLY : phase)
		{
		case INTENSE:
			return Color.web("#231F2B");
		case GRUMBLING:
			return Color.web("#24141A");
		default:
			return NIGHT;
		}
	}

	public static Color skyHorizon(BattlePhase phase)
	{
		switch (phase == null ? BattlePhase.EARLY : phase)
		{
		case INTENSE:
			return Color.web("#8A5136");
		case GRUMBLING:
			return Color.web("#8E2E22");
		default:
			return HORIZON;
		}
	}

	public static String phaseName(BattlePhase phase)
	{
		switch (phase == null ? BattlePhase.EARLY : phase)
		{
		case INTENSE:
			return "Intense";
		case GRUMBLING:
			return "Grumbling";
		default:
			return "Early";
		}
	}
}
