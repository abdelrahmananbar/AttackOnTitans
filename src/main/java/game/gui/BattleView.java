package game.gui;

import game.engine.Battle;
import game.engine.BattlePhase;
import game.engine.exceptions.InsufficientResourcesException;
import game.engine.exceptions.InvalidLaneException;
import game.engine.lanes.Lane;
import game.engine.weapons.WeaponRegistry;
import game.gui.audio.Music;
import game.gui.audio.Sfx;
import javafx.animation.FadeTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/** The battle screen: status across the top, the lanes, and the weapon shop below. */
final class BattleView
{
	private static final KeyCode[] BUY_KEYS = { KeyCode.Q, KeyCode.W, KeyCode.E, KeyCode.R };

	private final GameApp app;
	private final Battle battle;
	private final Difficulty difficulty;
	private final StackPane root = new StackPane();
	private final Battlefield field;
	private final VBox toasts = new VBox(8);
	private final StackPane overlay = new StackPane();

	private final Label score = Ui.display("0", 22);
	private final Label turn = Ui.display("1", 22);
	private final Label resources = Ui.display("0", 22);
	private final Label phase = new Label();
	private final Label target = Ui.display("Wall 1", 17);
	private final Button[] shop = new Button[4];
	private final Button aiButton = Ui.button("Let AI play", "btn-secondary");
	private final Button endTurn = Ui.button("End turn", "btn-primary");
	private final Button soundButton = Ui.button("", "btn-quiet");

	private int selectedLane;
	private int kills;
	private boolean busy;
	private boolean over;

	private interface EngineAction
	{
		void run() throws Exception;
	}

	BattleView(GameApp app, Battle battle, Difficulty difficulty)
	{
		this.app = app;
		this.battle = battle;
		this.difficulty = difficulty;
		this.field = new Battlefield(battle, app.sound(), this::selectLane);

		BorderPane layout = new BorderPane();
		layout.setTop(buildHud());
		layout.setBottom(buildShop());

		toasts.setAlignment(Pos.TOP_CENTER);
		toasts.setPadding(new Insets(14, 0, 0, Battlefield.PANEL));
		toasts.setMouseTransparent(true);
		toasts.setPickOnBounds(false);
		StackPane center = new StackPane(field, toasts);
		layout.setCenter(center);

		overlay.setPickOnBounds(false);
		root.getChildren().addAll(layout, overlay);

		refresh();
		app.sound().music(Music.Track.CALM);
	}

	Parent node()
	{
		return root;
	}

	void stop()
	{
		field.stop();
	}

	/** Lets screenshots and tests play a turn without user input. */
	Battlefield field()
	{
		return field;
	}

	// ------------------------------------------------------------------
	// Layout
	// ------------------------------------------------------------------

	private HBox buildHud()
	{
		phase.getStyleClass().add("phase");
		resources.getStyleClass().add("resources");
		resources.setStyle(resources.getStyle() + " -fx-text-fill: #FFE2A0;");

		VBox phaseBox = new VBox(4, Ui.text("Phase", "stat-label"), phase);
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);

		soundButton.setOnAction(e -> {
			app.toggleMute();
			updateSoundLabel();
		});
		updateSoundLabel();
		Button menu = Ui.button("Menu", "btn-quiet");
		menu.setOnAction(e -> confirmLeave());

		HBox hud = new HBox(stat("Score", score), stat("Turn", turn), phaseBox, spacer, stat("Resources", resources),
				new HBox(4, soundButton, menu));
		hud.getStyleClass().add("hud");
		return hud;
	}

	private static VBox stat(String label, Label value)
	{
		VBox box = new VBox(0, Ui.text(label, "stat-label"), value);
		box.setAlignment(Pos.CENTER_LEFT);
		return box;
	}

	private HBox buildShop()
	{
		VBox targetBox = new VBox(0, Ui.text("Buying for", "stat-label"), target);
		targetBox.setMinWidth(Battlefield.PANEL - 16 - 12);
		targetBox.setPrefWidth(Battlefield.PANEL - 16 - 12);
		targetBox.setAlignment(Pos.CENTER_LEFT);

		HBox cards = new HBox(8);
		HBox.setHgrow(cards, Priority.ALWAYS);
		for (int i = 0; i < 4; i++)
		{
			shop[i] = weaponCard(i);
			cards.getChildren().add(shop[i]);
		}

		aiButton.setGraphic(Ui.key("A"));
		aiButton.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
		aiButton.setGraphicTextGap(10);
		aiButton.setTooltip(new Tooltip("The built-in AI looks ahead several turns and plays the move it rates best."));
		aiButton.setOnAction(e -> runTurn(battle::AiMovement, true));

		Label spaceKey = Ui.key("Space");
		endTurn.setGraphic(spaceKey);
		endTurn.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
		endTurn.setGraphicTextGap(10);
		endTurn.setOnAction(e -> runTurn(battle::passTurn, false));

		aiButton.setMaxWidth(Double.MAX_VALUE);
		endTurn.setMaxWidth(Double.MAX_VALUE);
		aiButton.setStyle("-fx-padding: 4 14; -fx-font-size: 13px;");
		endTurn.setStyle("-fx-padding: 6 14;");
		VBox actions = new VBox(6, endTurn, aiButton);
		actions.setAlignment(Pos.CENTER);
		actions.setMinWidth(Region.USE_PREF_SIZE);

		HBox bar = new HBox(targetBox, cards, actions);
		bar.getStyleClass().add("shop");
		return bar;
	}

	private Button weaponCard(int index)
	{
		WeaponRegistry w = registry(index + 1);
		Label name = Ui.text(Theme.WEAPON_NAMES[index], "weapon-name");
		Label effect = Ui.text(effectText(index, w), "weapon-effect");
		name.setWrapText(true);
		effect.setWrapText(true);
		VBox info = new VBox(1, name, effect);
		info.setMinWidth(70);
		info.setAlignment(Pos.CENTER_LEFT);
		HBox.setHgrow(info, Priority.ALWAYS);

		Label price = Ui.display(String.valueOf(w.getPrice()), 16);
		price.setStyle(price.getStyle() + " -fx-text-fill: #FFE2A0;");
		price.setMinWidth(Region.USE_PREF_SIZE);
		Label key = Ui.key(BUY_KEYS[index].getName());
		VBox right = new VBox(3, price, key);
		right.setAlignment(Pos.CENTER_RIGHT);

		javafx.scene.image.ImageView icon = Ui.weaponIcon(index, 50);
		HBox content = new HBox(6, icon, info, right);
		content.setAlignment(Pos.CENTER_LEFT);

		Button b = new Button();
		b.getStyleClass().add("weapon");
		b.setGraphic(content);
		b.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(b, Priority.ALWAYS);
		b.setTooltip(new Tooltip(Theme.WEAPON_NAMES[index] + ": " + effectText(index, w) + ". Fires every turn. Costs "
				+ w.getPrice() + " resources."));
		b.setOnAction(e -> buy(index + 1));
		return b;
	}

	private static String effectText(int index, WeaponRegistry w)
	{
		switch (index)
		{
		case TurnReport.SHELL:
			return w.getDamage() + " damage to the 5 closest";
		case TurnReport.SPEAR:
			return w.getDamage() + " damage to the closest";
		case TurnReport.VOLLEY:
			return w.getDamage() + " damage to all at " + w.getMinRange() + "-" + w.getMaxRange() + " m";
		default:
			return w.getDamage() + " damage at the wall";
		}
	}

	private WeaponRegistry registry(int code)
	{
		return battle.getWeaponFactory().getWeaponShop().get(code);
	}

	// ------------------------------------------------------------------
	// Input
	// ------------------------------------------------------------------

	void onKey(KeyEvent e)
	{
		if (!overlay.getChildren().isEmpty())
		{
			if (e.getCode() == KeyCode.ESCAPE && !over)
			{
				overlay.getChildren().clear();
				e.consume();
			}
			return;
		}
		KeyCode code = e.getCode();
		if (code.isDigitKey())
		{
			int lane = code.getName().charAt(code.getName().length() - 1) - '1';
			if (lane >= 0 && lane < difficulty.lanes)
			{
				selectLane(lane);
			}
			e.consume();
			return;
		}
		for (int i = 0; i < BUY_KEYS.length; i++)
		{
			if (code == BUY_KEYS[i])
			{
				buy(i + 1);
				e.consume();
				return;
			}
		}
		switch (code)
		{
		case SPACE:
		case ENTER:
			runTurn(battle::passTurn, false);
			e.consume();
			break;
		case A:
			runTurn(battle::AiMovement, true);
			e.consume();
			break;
		case M:
			app.toggleMute();
			updateSoundLabel();
			e.consume();
			break;
		case UP:
			cycleLane(-1);
			e.consume();
			break;
		case DOWN:
			cycleLane(1);
			e.consume();
			break;
		case H:
			overlay.getChildren().setAll(HelpPanel.create(() -> overlay.getChildren().clear()));
			e.consume();
			break;
		case ESCAPE:
			confirmLeave();
			e.consume();
			break;
		default:
			break;
		}
	}

	private void cycleLane(int step)
	{
		int n = difficulty.lanes;
		for (int k = 1; k <= n; k++)
		{
			int lane = ((selectedLane + step * k) % n + n) % n;
			if (!battle.getOriginalLanes().get(lane).isLaneLost())
			{
				selectLane(lane);
				return;
			}
		}
	}

	private void selectLane(int lane)
	{
		if (over)
		{
			return;
		}
		if (battle.getOriginalLanes().get(lane).isLaneLost())
		{
			toast("Wall " + (lane + 1) + " has fallen. Choose a standing wall.", true);
			app.sound().play(Sfx.ERROR);
			return;
		}
		if (lane != selectedLane)
		{
			app.sound().play(Sfx.CLICK);
		}
		selectedLane = lane;
		field.setSelected(lane);
		target.setText("Wall " + (lane + 1));
	}

	private void buy(int code)
	{
		if (busy || over)
		{
			return;
		}
		Lane lane = battle.getOriginalLanes().get(selectedLane);
		WeaponRegistry w = registry(code);
		if (w.getPrice() > battle.getResourcesGathered())
		{
			toast(Theme.WEAPON_NAMES[code - 1] + " costs " + w.getPrice() + ". You have " + battle.getResourcesGathered()
					+ ". Kill titans to earn more.", true);
			app.sound().play(Sfx.ERROR);
			return;
		}
		runTurn(() -> battle.purchaseWeapon(code, lane), false);
	}

	// ------------------------------------------------------------------
	// Turns
	// ------------------------------------------------------------------

	private void runTurn(EngineAction action, boolean ai)
	{
		if (busy || over)
		{
			return;
		}
		TurnReport.Snapshot before = TurnReport.snapshot(battle);
		try
		{
			action.run();
		}
		catch (InsufficientResourcesException e)
		{
			toast("Not enough resources for that weapon.", true);
			app.sound().play(Sfx.ERROR);
			return;
		}
		catch (InvalidLaneException e)
		{
			toast("That wall has fallen. Choose a standing wall.", true);
			app.sound().play(Sfx.ERROR);
			return;
		}
		catch (Exception e)
		{
			toast("Something went wrong: " + e.getMessage(), true);
			return;
		}

		TurnReport report = TurnReport.between(before, battle);
		if (ai)
		{
			describeAiMove(report);
		}
		setBusy(true);
		field.play(report, () -> afterTurn(report));
	}

	private void describeAiMove(TurnReport report)
	{
		for (int i = 0; i < report.lanes.size(); i++)
		{
			int type = report.lanes.get(i).purchasedType;
			if (type >= 0)
			{
				toast("AI bought " + Theme.WEAPON_NAMES[type].toLowerCase() + " for wall " + (i + 1) + ".", false);
				return;
			}
		}
		toast("AI ended the turn.", false);
	}

	private void afterTurn(TurnReport report)
	{
		for (TurnReport.LaneReport r : report.lanes)
		{
			for (TurnReport.Hit h : r.hits)
			{
				if (h.killed)
				{
					kills++;
				}
			}
		}

		if (report.phaseChanged())
		{
			BattlePhase p = battle.getBattlePhase();
			app.sound().play(Sfx.PHASE);
			app.sound().music(p == BattlePhase.GRUMBLING ? Music.Track.GRUMBLING : Music.Track.INTENSE);
			toast(p == BattlePhase.INTENSE ? "The Intense phase has begun. Abnormal and armored titans lead the way."
					: "The Grumbling has begun. Only colossal titans now, and more of them every 5 turns.", false);
		}

		if (battle.getOriginalLanes().get(selectedLane).isLaneLost())
		{
			cycleLane(1);
		}

		setBusy(false);
		refresh();

		if (battle.isGameOver())
		{
			showGameOver();
		}
	}

	private void setBusy(boolean busy)
	{
		this.busy = busy;
		refresh();
	}

	private void refresh()
	{
		score.setText(String.format("%,d", battle.getScore()));
		turn.setText(String.valueOf(battle.getNumberOfTurns()));
		resources.setText(String.format("%,d", battle.getResourcesGathered()));
		BattlePhase p = battle.getBattlePhase();
		phase.setText(Theme.phaseName(p));
		phase.getStyleClass().removeAll("phase-early", "phase-intense", "phase-grumbling");
		phase.getStyleClass().add("phase-" + Theme.phaseName(p).toLowerCase());
		target.setText("Wall " + (selectedLane + 1));
		field.setSelected(selectedLane);

		boolean locked = busy || over;
		for (int i = 0; i < 4; i++)
		{
			shop[i].setDisable(locked || registry(i + 1).getPrice() > battle.getResourcesGathered());
		}
		aiButton.setDisable(locked);
		endTurn.setDisable(locked);
	}

	private void updateSoundLabel()
	{
		soundButton.setText(app.sound().isMuted() ? "Sound off" : "Sound on");
	}

	private void toast(String message, boolean error)
	{
		Ui.toast(toasts, message, error);
	}

	// ------------------------------------------------------------------
	// Overlays
	// ------------------------------------------------------------------

	private void confirmLeave()
	{
		if (over)
		{
			app.showMenu();
			return;
		}
		Label title = Ui.display("Leave this battle?", 26);
		Label body = Ui.text("Your progress in this battle will be lost.", "panel-text");
		Button stay = Ui.button("Keep defending", "btn-primary");
		stay.setOnAction(e -> overlay.getChildren().clear());
		Button leave = Ui.button("Leave to menu", "btn-secondary");
		leave.setOnAction(e -> app.showMenu());
		HBox buttons = new HBox(10, leave, stay);
		buttons.setAlignment(Pos.CENTER_RIGHT);
		VBox panel = new VBox(title, body, buttons);
		panel.getStyleClass().add("panel");
		panel.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE);
		StackPane scrim = new StackPane(panel);
		scrim.getStyleClass().add("scrim");
		overlay.getChildren().setAll(scrim);
		stay.requestFocus();
	}

	private void showGameOver()
	{
		over = true;
		refresh();
		app.sound().music(Music.Track.CALM);
		app.sound().play(Sfx.GAME_OVER);

		Label title = Ui.display("The walls have fallen", 34);
		int turns = Math.max(0, battle.getNumberOfTurns() - 1);
		Label body = Ui.text("You held out for " + turns + (turns == 1 ? " turn" : " turns") + " on "
				+ difficulty.label.toLowerCase() + ".", "panel-text");

		HBox stats = new HBox(36, stat("Score", Ui.display(String.format("%,d", battle.getScore()), 30)), stat(
				"Turns survived", Ui.display(String.valueOf(turns), 30)), stat("Titans killed", Ui.display(String
						.valueOf(kills), 30)));
		stats.setPadding(new Insets(6, 0, 10, 0));

		Button again = Ui.button("Play again", "btn-primary");
		again.setOnAction(e -> app.startBattle(difficulty));
		Button menu = Ui.button("Main menu", "btn-secondary");
		menu.setOnAction(e -> app.showMenu());
		HBox buttons = new HBox(10, menu, again);
		buttons.setAlignment(Pos.CENTER_RIGHT);

		VBox panel = new VBox(title, body, stats, buttons);
		panel.getStyleClass().add("panel");
		panel.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE);

		StackPane scrim = new StackPane(panel);
		scrim.getStyleClass().add("scrim");
		scrim.setOpacity(0);
		overlay.getChildren().setAll(scrim);
		FadeTransition fade = new FadeTransition(Duration.millis(700), scrim);
		fade.setDelay(Duration.millis(500));
		fade.setToValue(1);
		fade.play();
		again.requestFocus();
	}
}
