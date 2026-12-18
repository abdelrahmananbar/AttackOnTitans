package game.gui;

import java.io.IOException;

import game.engine.Battle;
import game.gui.audio.Music;
import game.gui.audio.SoundEngine;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/** The application: owns the window, the sound engine and screen changes. */
public class GameApp extends Application
{
	private final StackPane root = new StackPane();
	private SoundEngine sound;
	private MenuView menu;
	private BattleView battleView;

	@Override
	public void start(Stage stage)
	{
		sound = new SoundEngine();
		sound.start();

		root.setStyle("-fx-font-family: '" + Theme.BODY + "';");
		Scene scene = new Scene(root, 1280, 800);
		scene.getStylesheets().add(GameApp.class.getResource("styles.css").toExternalForm());
		scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
			if (battleView != null)
			{
				battleView.onKey(e);
			}
			else if (menu != null)
			{
				menu.onKey(e);
			}
		});

		stage.setTitle("Attack on Titans");
		stage.setMinWidth(1080);
		stage.setMinHeight(700);
		stage.getIcons().add(icon(64));
		stage.setScene(scene);
		showMenu();
		stage.show();
	}

	@Override
	public void stop()
	{
		if (sound != null)
		{
			sound.shutdown();
		}
	}

	SoundEngine sound()
	{
		return sound;
	}

	void toggleMute()
	{
		sound.setMuted(!sound.isMuted());
	}

	void showMenu()
	{
		stopViews();
		menu = new MenuView(this);
		root.getChildren().setAll(menu.node());
		sound.music(Music.Track.CALM);
	}

	void startBattle(Difficulty difficulty)
	{
		Battle battle;
		try
		{
			battle = new Battle(1, 0, Difficulty.SPAWN_DISTANCE, difficulty.lanes, difficulty.resourcesPerLane);
		}
		catch (IOException e)
		{
			Alert alert = new Alert(Alert.AlertType.ERROR, "The game data could not be loaded (" + e.getMessage()
					+ "). Make sure titans.csv and weapons.csv are next to the game or inside the jar.");
			alert.setHeaderText("Could not start the battle");
			alert.showAndWait();
			return;
		}
		stopViews();
		battleView = new BattleView(this, battle, difficulty);
		root.getChildren().setAll(battleView.node());
	}

	private void stopViews()
	{
		if (menu != null)
		{
			menu.stop();
			menu = null;
		}
		if (battleView != null)
		{
			battleView.stop();
			battleView = null;
		}
	}

	/** The window icon: a crenellated wall section with a brass band, drawn at start-up. */
	static Image icon(int size)
	{
		Canvas c = new Canvas(size, size);
		GraphicsContext g = c.getGraphicsContext2D();
		double u = size / 16.0;
		g.setFill(Theme.NIGHT);
		g.fillRoundRect(0, 0, size, size, u * 4, u * 4);
		g.setFill(Theme.STONE);
		g.fillRect(u * 3, u * 6, u * 10, u * 8);
		for (int i = 0; i < 3; i++)
		{
			g.fillRect(u * (3 + i * 4), u * 3, u * 2, u * 3);
		}
		g.setFill(Theme.STONE_DARK);
		g.fillRect(u * 3, u * 9, u * 10, u * 0.6);
		g.fillRect(u * 3, u * 11.5, u * 10, u * 0.6);
		g.fillRect(u * 7.7, u * 6, u * 0.6, u * 3);
		g.setFill(Theme.BRASS);
		g.fillRect(u * 3, u * 6, u * 10, u * 0.8);
		SnapshotParameters p = new SnapshotParameters();
		p.setFill(Color.TRANSPARENT);
		return c.snapshot(p, null);
	}
}
