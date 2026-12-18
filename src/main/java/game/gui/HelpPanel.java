package game.gui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** The rules, written for someone who has never played. */
final class HelpPanel
{
	private HelpPanel()
	{
	}

	static Node create(Runnable close)
	{
		Label title = Ui.display("How to play", 28);

		Label intro = Ui.text("Titans spawn on the right and walk toward your walls. When one reaches a wall it "
				+ "strikes it every turn. You lose when every wall has fallen, so hold out as long as you can.",
				"panel-text");
		intro.setWrapText(true);

		Label turns = Ui.text("Each turn, choose a wall and either buy one weapon for it or end the turn. "
				+ "Buying a weapon also ends the turn. Weapons fire on their own at the start of every turn, and "
				+ "every kill earns resources and score.", "panel-text");
		turns.setWrapText(true);

		GridPane weapons = new GridPane();
		weapons.setHgap(12);
		weapons.setVgap(8);
		String[][] rows = { { "Piercing cannon", "Hits the 5 closest titans." },
				{ "Sniper cannon", "Hits the closest titan, hard." },
				{ "Volley spread cannon", "Hits every titan between 20 and 50 m away." },
				{ "Wall trap", "Hits a titan standing at the wall." } };
		for (int i = 0; i < rows.length; i++)
		{
			weapons.add(Ui.weaponIcon(i, 40), 0, i);
			Label name = Ui.text(rows[i][0], "weapon-name");
			weapons.add(name, 1, i);
			weapons.add(Ui.text(rows[i][1], "panel-text"), 2, i);
		}

		Label phases = Ui.text("The battle escalates in phases. Early runs to turn 14, Intense to turn 29, then "
				+ "Grumbling sends only colossal titans, and from turn 35 the number arriving doubles every 5 turns.",
				"panel-text");
		phases.setWrapText(true);

		HBox keys = new HBox(14, keyHint("1-5", "choose wall"), keyHint("Q W E R", "buy"), keyHint("Space",
				"end turn"), keyHint("A", "let the AI play"), keyHint("M", "sound"));
		keys.setAlignment(Pos.CENTER_LEFT);

		Button ok = Ui.button("Got it", "btn-primary");
		ok.setOnAction(e -> close.run());
		HBox actions = new HBox(ok);
		actions.setAlignment(Pos.CENTER_RIGHT);

		VBox panel = new VBox(title, intro, turns, weapons, phases, keys, actions);
		panel.getStyleClass().add("panel");
		panel.setMaxWidth(660);
		panel.setMaxHeight(VBox.USE_PREF_SIZE);

		StackPane scrim = new StackPane(panel);
		scrim.getStyleClass().add("scrim");
		scrim.setOnMouseClicked(e -> {
			if (e.getTarget() == scrim)
			{
				close.run();
			}
		});
		ok.sceneProperty().addListener((obs, was, now) -> {
			if (now != null)
			{
				ok.requestFocus();
			}
		});
		return scrim;
	}

	private static HBox keyHint(String key, String action)
	{
		HBox box = new HBox(6, Ui.key(key), Ui.text(action, "panel-muted"));
		box.setAlignment(Pos.CENTER_LEFT);
		return box;
	}
}
