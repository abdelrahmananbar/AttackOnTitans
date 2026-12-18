package game.gui;

import javafx.application.Application;

/**
 * Entry point. A separate class that does not extend {@link Application}
 * lets the shaded jar start JavaFX without module-path flags.
 */
public final class Launcher
{
	private Launcher()
	{
	}

	public static void main(String[] args)
	{
		Application.launch(GameApp.class, args);
	}
}
