package game.gui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/** Small helpers shared by the menu and battle screens. */
final class Ui
{
	private Ui()
	{
	}

	/** Display serif, set inline so it wins over stylesheet font rules. */
	static Label display(String text, double size)
	{
		Label l = new Label(text);
		l.setStyle("-fx-font-family: '" + Theme.DISPLAY + "'; -fx-font-weight: bold; -fx-font-size: " + size + "px;");
		return l;
	}

	static Label text(String text, String styleClass)
	{
		Label l = new Label(text);
		l.getStyleClass().add(styleClass);
		return l;
	}

	static Button button(String text, String styleClass)
	{
		Button b = new Button(text);
		b.getStyleClass().add(styleClass);
		return b;
	}

	/** A rendered weapon sprite, for the shop and the help screen. */
	static javafx.scene.image.ImageView weaponIcon(int type, double size)
	{
		javafx.scene.image.ImageView v = new javafx.scene.image.ImageView(Assets.get().weapons[type]);
		v.setFitWidth(size);
		v.setFitHeight(size);
		v.setSmooth(true);
		return v;
	}

	static Label key(String key)
	{
		Label l = new Label(key);
		l.getStyleClass().add("key");
		l.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
		return l;
	}

	/** Shows a short message that fades out on its own. */
	static void toast(Pane host, String message, boolean error)
	{
		Label toast = new Label(message);
		toast.getStyleClass().addAll("toast", error ? "toast-error" : "toast-info");
		toast.setWrapText(true);
		toast.setMaxWidth(560);
		toast.setMouseTransparent(true);
		host.getChildren().add(0, toast);
		while (host.getChildren().size() > 3)
		{
			host.getChildren().remove(host.getChildren().size() - 1);
		}

		FadeTransition in = new FadeTransition(Duration.millis(140), toast);
		in.setFromValue(0);
		in.setToValue(1);
		PauseTransition hold = new PauseTransition(Duration.seconds(error ? 3.2 : 2.6));
		FadeTransition out = new FadeTransition(Duration.millis(400), toast);
		out.setToValue(0);
		SequentialTransition seq = new SequentialTransition(in, hold, out);
		seq.setOnFinished(e -> host.getChildren().remove(toast));
		seq.play();
	}
}
