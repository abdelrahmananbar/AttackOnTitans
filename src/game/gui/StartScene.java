package game.gui;

import java.io.File;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;

public class StartScene {
private AnchorPane start;
private Button button1;
private Label instruction;
private RadioButton rb1;
private RadioButton rb2;
private Button Instr;

public StartScene(){
	start=new AnchorPane();
	button1=new Button();
	button1.setText("start");
	button1.setLayoutX(275);
	button1.setLayoutY(350);
	rb1= new RadioButton("Easy");
	rb2=new RadioButton("Hard");
	rb1.setLayoutX(250);
	rb1.setLayoutY(300);
	rb1.setSelected(true);
	rb2.setLayoutX(325);
	rb2.setLayoutY(300);
	ToggleGroup t= new ToggleGroup();
	rb1.setToggleGroup(t);
	rb2.setToggleGroup(t);
	Instr= new Button("Instructions");
	Instr.setLayoutX(600);
	Instr.setLayoutY(600);;
	start.getChildren().addAll(rb1,rb2,Instr,button1);
//	 Image backgroundImage = new Image("file:kokooo.jpg");
//     // Create a background image object
//     BackgroundImage background = new BackgroundImage(backgroundImage, BackgroundRepeat.NO_REPEAT, BackgroundRepeat.NO_REPEAT, null, new BackgroundSize(BackgroundSize.AUTO, BackgroundSize.AUTO, false, false, true, false));
//     // Set the background image
//     start.setBackground(new Background(background));

	
/* File mediaFile =new File("./src/game/gui/start.mp4");
    Media media =new Media(mediaFile.toURI().toString());
   MediaPlayer introMediaPlayer =new MediaPlayer(media);
 MediaView introMediaView = new MediaView(introMediaPlayer);
 introMediaPlayer.setAutoPlay(true);
   introMediaView.setMediaPlayer(introMediaPlayer);
  introMediaView.fitHeightProperty().bind(start.heightProperty());
    introMediaView.fitWidthProperty().bind(start.widthProperty());;
  introMediaView.setVisible(true);
  start.getChildren().add(introMediaView);*/
	
    
	
}



public RadioButton getRb1() {
	return rb1;
}



public RadioButton getRb2() {
	return rb2;
}



public Button getButton1() {
	return button1;
}
public Button getInstruc(){
	return Instr;
}



public HBox placeUIComponents(){
	HBox view = new HBox();
	view.getChildren().addAll(start);
	return view;
}

}
