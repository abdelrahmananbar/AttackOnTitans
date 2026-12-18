package game.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import game.gui.audio.Sfx;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;

/**
 * The title screen: a pre-rendered wall at dusk with the game's name carved into
 * its stone, while titan sprites cross the plain at its foot.
 */
final class MenuView
{
	private final GameApp app;
	private final StackPane root = new StackPane();
	private final Canvas backdrop = new Canvas();
	private final Canvas canvas = new Canvas();
	private final Assets assets = Assets.get();
	private double backW;
	private double backH;
	private double coverScale = 1;
	private double coverY;
	private final ToggleGroup difficulty = new ToggleGroup();
	private final Pane overlayHost = new StackPane();
	private final List<Walker> walkers = new ArrayList<>();
	private final List<double[]> embers = new ArrayList<>();
	private final Random random = new Random(3);
	private final AnimationTimer timer;
	private final Button soundToggle;
	private double time;
	private long last;

	private static final class Walker
	{
		int kind;
		double x;
		double depth;
		double speed;
		double walk;
	}

	MenuView(GameApp app)
	{
		this.app = app;

		Pane canvasHost = new Pane(backdrop, canvas);
		for (Canvas c : new Canvas[] { backdrop, canvas })
		{
			c.setManaged(false);
			c.widthProperty().bind(canvasHost.widthProperty());
			c.heightProperty().bind(canvasHost.heightProperty());
		}

		int[] kinds = { 0, 1, 0, 2, 3 };
		double[] depths = { 0.35, 0.8, 1.0, 0.6, 0.15 };
		for (int i = 0; i < kinds.length; i++)
		{
			Walker w = new Walker();
			w.kind = kinds[i];
			w.depth = depths[i];
			w.x = 0.1 + i * 0.21;
			w.speed = (w.kind == Assets.ABNORMAL ? 0.022 : 0.012) * (0.6 + w.depth * 0.5);
			w.walk = i * 1.7;
			walkers.add(w);
		}

		HBox choices = new HBox(8);
		choices.setAlignment(Pos.CENTER);
		for (Difficulty d : Difficulty.values())
		{
			ToggleButton t = new ToggleButton();
			t.getStyleClass().add("difficulty");
			t.setToggleGroup(difficulty);
			t.setUserData(d);
			t.setMaxWidth(Double.MAX_VALUE);
			HBox.setHgrow(t, javafx.scene.layout.Priority.ALWAYS);
			Label title = Ui.display(d.label, 17);
			title.getStyleClass().add("difficulty-title");
			Label detail = Ui.text(d.detail(), "difficulty-detail");
			VBox box = new VBox(1, title, detail);
			box.setAlignment(Pos.CENTER);
			t.setGraphic(box);
			t.setOnAction(e -> {
				if (!t.isSelected())
				{
					t.setSelected(true);
				}
				app.sound().play(Sfx.CLICK);
			});
			choices.getChildren().add(t);
		}
		difficulty.selectToggle(difficulty.getToggles().get(0));

		Button start = Ui.button("Defend the walls", "btn-primary");
		start.setDefaultButton(true);
		start.setOnAction(e -> begin());
		Button help = Ui.button("How to play", "btn-secondary");
		help.setOnAction(e -> showHelp());
		soundToggle = Ui.button("", "btn-quiet");
		updateSoundLabel();
		soundToggle.setOnAction(e -> {
			app.toggleMute();
			updateSoundLabel();
		});
		for (Button b : new Button[] { start, help })
		{
			b.setMaxWidth(Double.MAX_VALUE);
		}

		VBox menu = new VBox(8, choices, start, help);
		menu.getStyleClass().add("menu-panel");
		menu.setAlignment(Pos.CENTER);
		menu.setMaxWidth(380);
		menu.setMaxHeight(Region.USE_PREF_SIZE);

		BorderPane chrome = new BorderPane();
		chrome.setPickOnBounds(false);
		chrome.setBottom(menu);
		HBox top = new HBox(soundToggle);
		top.setAlignment(Pos.TOP_RIGHT);
		top.setPadding(new Insets(14, 16, 0, 0));
		top.setPickOnBounds(false);
		chrome.setTop(top);
		BorderPane.setAlignment(menu, Pos.CENTER);
		BorderPane.setMargin(menu, new Insets(0, 0, 22, 0));

		overlayHost.setPickOnBounds(false);
		root.getChildren().addAll(canvasHost, chrome, overlayHost);

		timer = new AnimationTimer()
		{
			@Override
			public void handle(long now)
			{
				double dt = last == 0 ? 0.016 : Math.min(0.05, (now - last) / 1e9);
				last = now;
				tick(dt);
				render();
			}
		};
		timer.start();
	}

	void onKey(KeyEvent e)
	{
		if (!overlayHost.getChildren().isEmpty())
		{
			if (e.getCode() == KeyCode.ESCAPE || e.getCode() == KeyCode.ENTER)
			{
				overlayHost.getChildren().clear();
				e.consume();
			}
			return;
		}
		if (e.getCode() == KeyCode.LEFT || e.getCode() == KeyCode.RIGHT)
		{
			int i = difficulty.getToggles().indexOf(difficulty.getSelectedToggle());
			int n = difficulty.getToggles().size();
			i = (i + (e.getCode() == KeyCode.LEFT ? n - 1 : 1)) % n;
			difficulty.selectToggle(difficulty.getToggles().get(i));
			app.sound().play(Sfx.CLICK);
			e.consume();
		}
		else if (e.getCode() == KeyCode.H)
		{
			showHelp();
			e.consume();
		}
		else if (e.getCode() == KeyCode.M)
		{
			app.toggleMute();
			updateSoundLabel();
			e.consume();
		}
	}

	Parent node()
	{
		return root;
	}

	void stop()
	{
		timer.stop();
	}

	/** Advances the animation and draws one frame, for screenshots. */
	void renderNow(double seconds)
	{
		for (double t = 0; t < seconds; t += 1 / 60.0)
		{
			tick(1 / 60.0);
		}
		render();
	}

	private void updateSoundLabel()
	{
		soundToggle.setText(app.sound().isMuted() ? "Sound: off" : "Sound: on");
	}

	private void begin()
	{
		app.sound().play(Sfx.CLICK);
		Difficulty d = (Difficulty) difficulty.getSelectedToggle().getUserData();
		app.startBattle(d);
	}

	void showHelp()
	{
		overlayHost.getChildren().setAll(HelpPanel.create(() -> overlayHost.getChildren().clear()));
	}

	// ------------------------------------------------------------------

	private void tick(double dt)
	{
		time += dt;
		for (Walker w : walkers)
		{
			w.x -= w.speed * dt;
			w.walk += dt * (w.kind == Assets.ABNORMAL ? 7 : w.kind == Assets.COLOSSAL ? 3 : 4.5);
			if (w.x < -0.12)
			{
				w.x = 1.12;
			}
		}
		if (random.nextDouble() < dt * 9)
		{
			embers.add(new double[] { random.nextDouble(), 1.02, 0, 3 + random.nextDouble() * 4,
					0.8 + random.nextDouble() * 1.6 });
		}
		embers.removeIf(e -> {
			e[2] += dt;
			e[1] -= dt * 0.05;
			e[0] += Math.sin(time + e[3]) * dt * 0.004;
			return e[2] > e[3];
		});
	}

	private void render()
	{
		double w = canvas.getWidth();
		double h = canvas.getHeight();
		if (w <= 0 || h <= 0)
		{
			return;
		}
		// The rendered backdrop only needs redrawing when the window changes size.
		if (w != backW || h != backH)
		{
			backW = w;
			backH = h;
			GraphicsContext b = backdrop.getGraphicsContext2D();
			Image img = assets.menu;
			coverScale = Math.max(w / img.getWidth(), h / img.getHeight());
			coverY = (h - img.getHeight() * coverScale) * 0.35;
			b.drawImage(img, (w - img.getWidth() * coverScale) / 2, coverY, img.getWidth() * coverScale, img
					.getHeight() * coverScale);
			b.setFill(new RadialGradient(0, 0, w / 2, h * 0.45, Math.max(w, h) * 0.75, false, CycleMethod.NO_CYCLE,
					new Stop(0.55, Color.TRANSPARENT), new Stop(1, Color.BLACK.deriveColor(0, 1, 1, 0.65))));
			b.fillRect(0, 0, w, h);
		}

		GraphicsContext g = canvas.getGraphicsContext2D();
		g.clearRect(0, 0, w, h);
		double wallBase = coverY + assets.menuWallBase * coverScale;

		// Titans cross the plain at the foot of the wall, far ones first.
		walkers.sort((a, b) -> Double.compare(a.depth, b.depth));
		for (Walker wk : walkers)
		{
			Assets.TitanSprites s = assets.titans[wk.kind];
			double feet = wallBase + (h - wallBase) * (0.08 + wk.depth * 0.5);
			double th = h * (wk.kind == Assets.COLOSSAL ? 0.42 : 0.17) * (0.5 + wk.depth * 0.5);
			double scale = th / s.height;
			Image[] frames = s.frames[Assets.WALK];
			double phase = wk.walk / (Math.PI * 2);
			int frame = (int) ((phase - Math.floor(phase)) * frames.length) % frames.length;
			double x = wk.x * w;
			g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.35));
			g.fillOval(x - th * 0.16, feet - th * 0.02, th * 0.32, th * 0.045);
			g.setGlobalAlpha(0.55 + wk.depth * 0.45);
			g.drawImage(frames[frame], x - s.anchorX * scale, feet - s.anchorY * scale, s.cell * scale, s.cell
					* scale);
			g.setGlobalAlpha(1);
		}

		// Low mist drifting across the plain.
		for (int i = 0; i < 3; i++)
		{
			double y = wallBase + (h - wallBase) * (0.1 + i * 0.25);
			double x = ((time * (8 + i * 5) + i * 300) % (w + 600)) - 600;
			g.setFill(new RadialGradient(0, 0, x + 300, y, 300, false, CycleMethod.NO_CYCLE, new Stop(0, Color.web(
					"#C9B79A", 0.08)), new Stop(1, Color.TRANSPARENT)));
			g.fillRect(x, y - 300, 600, 600);
		}

		for (double[] e : embers)
		{
			double life = e[2] / e[3];
			double a = Math.sin(Math.PI * life) * (0.6 + 0.4 * Math.sin(time * 9 + e[3] * 10));
			g.setFill(Theme.EMBER.deriveColor(0, 1, 1, Math.max(0, a)));
			g.fillOval(e[0] * w, e[1] * h, e[4], e[4]);
		}
	}
}
