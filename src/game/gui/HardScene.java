package game.gui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.PriorityQueue;

import game.engine.Battle;
import game.engine.lanes.Lane;
import game.engine.titans.AbnormalTitan;
import game.engine.titans.ColossalTitan;
import game.engine.titans.PureTitan;
import game.engine.titans.Titan;
import game.engine.weapons.PiercingCannon;
import game.engine.weapons.SniperCannon;
import game.engine.weapons.VolleySpreadCannon;
import game.engine.weapons.WallTrap;
import game.engine.weapons.Weapon;
import game.engine.weapons.WeaponRegistry;
import game.engine.weapons.factory.WeaponFactory;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
public class HardScene {
	private AnchorPane anchor;
	private Label label1;
	private Label label2;
	private Label label3;
	private Label label4;
	private Label label5;
	private Label label6;
	private Label label7;
	private Label label8;
	private Label label9;
	private Battle b;
	private Label[] labelLanes;
	private TextArea[] vivie;
	private AnchorPane[] anchors=new AnchorPane[5];
	private Button[] shop=new Button[4];
	private Button AI;
	public Button getAI() {
		return AI;
	}
	private RadioButton[] labeChoices=new RadioButton[5];
	public RadioButton[] getLabeChoices() {
		return labeChoices;
	}
	private Button pass;
	public Button[] getShop() {
		return shop;
	}
	private final String[] type=new String[]{"Piercing Cannon","Sniper Cannon","Volley Spread Cannon","Wall Trap"};

public HardScene(Battle b){
	this.b=b;
	anchor=new AnchorPane();
	label1= new Label();
	label2= new Label();
	label3= new Label();
	label4= new Label();
	label1.setText("Current Score:0");
	label2.setText("Current Turn:1");
	label3.setText("Current phase:Early");
	label4.setText("Current Resources: 625");
	this.labelsetter(label1, 0, 0);
	this.labelsetter(label2, 350, 0);
	this.labelsetter(label3, 700, 0);
	this.labelsetter(label4, 1050, 0);
	anchor.getChildren().addAll(label1,label2,label3,label4);
	HBox x= new HBox();
	x.setLayoutX(570);
	x.setLayoutY(780);
	for(int i=0;i<4;i++){
		Button m= this.addWeaponToWeaponShop(i);
		x.getChildren().add(m);
	}
	anchor.getChildren().add(x);
	Button pass=new Button("passTurn");
	pass.setLayoutX(450);
	pass.setLayoutY(780);
	this.pass=pass;
	anchor.getChildren().add(pass);
	label5= new Label();
	label6= new Label();
	label7= new Label();
	label8= new Label();
	label9= new Label();
	label5.setText("Wall of Lane 1 \n WallCurrentHealth:10000 \n WallDangerLevel=0");
	label6.setText("Wall of Lane 2 \n WallCurrentHealth:10000 \n WallDangerLevel=0");
	label7.setText("Wall of Lane 3 \n WallCurrentHealth:10000 \n WallDangerLevel=0");
	label8.setText("Wall of Lane 4 \n WallCurrentHealth:10000 \n WallDangerLevel=0");
	label9.setText("Wall of Lane 5 \n WallCurrentHealth:10000 \n WallDangerLevel=0");
	this.labelsetter(label5, 0, 25);
	this.labelsetter(label6, 0, 175);
	this.labelsetter(label7, 0, 325);
	this.labelsetter(label8, 0, 475);
	this.labelsetter(label9, 0, 625);
	anchor.getChildren().addAll(label5,label6,label7,label9,label8);
	labelLanes= new Label[5];
	labelLanes[0]=label5;
	labelLanes[1]=label6;
	labelLanes[2]=label7;
	labelLanes[3]=label8;
	labelLanes[4]=label9;
	TextArea wak1=new TextArea("Weapon");
	TAsetter(wak1,0,90);
	TextArea wak2=new TextArea("Weapon");
	TAsetter(wak2,0,240);
	TextArea wak3=new TextArea("Weapon");
	TAsetter(wak3,0,389);
	TextArea wak4=new TextArea("Weapon");
	TAsetter(wak4,0,540);
	TextArea wak5=new TextArea("Weapon");
	TAsetter(wak5,0,690);
	vivie= new TextArea[]{wak1,wak2,wak3,wak4,wak5};
	anchor.getChildren().addAll(wak1,wak2,wak3,wak4,wak5);
	Label gamma= new Label();
	gamma.setText("What Lane You Want");
	gamma.setLayoutX(0);
	gamma.setLayoutY(780);
	RadioButton rb1=new RadioButton("Lane 1");
	RadioButton rb2=new RadioButton("Lane 2");
	RadioButton rb3=new RadioButton("Lane 3");
	rb1.setLayoutX(150);
	rb1.setLayoutY(780);
	rb1.setSelected(true);
	rb2.setLayoutX(300);
	rb2.setLayoutY(780);
	rb3.setLayoutX(150);
	rb3.setLayoutY(830);
	ToggleGroup t= new ToggleGroup();
	rb1.setToggleGroup(t);
	rb2.setToggleGroup(t);
	rb3.setToggleGroup(t);
	RadioButton rb4=new RadioButton("Lane 4");
	RadioButton rb5=new RadioButton("Lane 5");
	rb4.setLayoutX(300);
	rb4.setLayoutY(830);
	rb5.setLayoutX(450);
	rb5.setLayoutY(830);
	rb4.setToggleGroup(t);
	rb5.setToggleGroup(t);
	anchor.getChildren().addAll(rb1,rb2,rb3,gamma,rb4,rb5);
	labeChoices[0]=rb1;
	labeChoices[1]=rb2;
	labeChoices[2]=rb3;
	labeChoices[3]=rb4;
	labeChoices[4]=rb5;
	AnchorPane chi1=new AnchorPane();
	this.Gridysetter(chi1);
	chi1.setLayoutY(40);
	chi1.setLayoutX(200);
	AnchorPane chi2=new AnchorPane();
	this.Gridysetter(chi2);
	chi2.setLayoutY(190);
	chi2.setLayoutX(200);
	AnchorPane chi3=new AnchorPane();
	this.Gridysetter(chi3);
	chi3.setLayoutY(340);
	chi3.setLayoutX(200);
	AnchorPane chi4=new AnchorPane();
	this.Gridysetter(chi4);
	chi4.setLayoutY(490);
	chi4.setLayoutX(200);
	AnchorPane chi5=new AnchorPane();
	this.Gridysetter(chi5);
	chi5.setLayoutY(640);
	chi5.setLayoutX(200);
	anchors[0]=chi1;
	anchors[1]=chi2;
	anchors[2]=chi3;
	anchors[3]=chi4;
	anchors[4]=chi5;
	anchor.getChildren().addAll(chi1,chi2,chi3,chi4,chi5);
	Button AI = new Button();
	AI.setText("AI MOVEMENT");
	AI.setLayoutX(0);
	AI.setLayoutY(800);
	this.AI=AI;
    anchor.getChildren().add(AI);
}

private void Gridysetter (AnchorPane ja){
	ja.setPrefSize(1000, 150);
}
public void updateScore(){
	label1.setText("Current Score:"+b.getScore());
}
public void updateTurn(){
	label2.setText("Current no Turns:"+b.getNumberOfTurns());
}
public void updatePhase(){
	label3.setText("Current Phase:"+b.getBattlePhase().toString());
}
public void updateResources(){
	label4.setText("Current Resources:"+b.getResourcesGathered());
}
public void labelsetter(Label ja,int x,int y){
	ja.setLayoutX(x);
	ja.setLayoutY(y);
}
public void updateAll(Battle k){
	this.b=k;
	this.updateScore();
	this.updateLabelLanes();
	this.updatePhase();
	this.updateResources();
	this.updateScore();
	this.updateTitans();
	this.updateTurn();
	this.TAUpdater();
}
public Button getPass() {
	return pass;
}
private Button addWeaponToWeaponShop(int i){
	Button x= new Button();
	WeaponFactory m= b.getWeaponFactory();
	HashMap<Integer, WeaponRegistry> n=m.getWeaponShop();
	WeaponRegistry z=n.get(i+1);
	String name=z.getName();
	int price= z.getPrice();
	int damage= z.getDamage();
	x.setText("Name: "+name+"\n"+"Price: "+price+"\n"+"Damage Points: "+damage+"\n Type:"+type[i]);
	shop[i]=x;
	return x;
}
public HBox placeUIComponents(){
	HBox view = new HBox();
	view.getChildren().addAll(anchor);
	return view;
}
public void updateLabelLanes(){
	int i=0;
	while(i<5){
		Lane z=b.getOriginalLanes().get(i);
		int WallHealth= z.getLaneWall().getCurrentHealth();
		if(WallHealth!=0){
		labelLanes[i].setText("Wall of Lane"+(i+1)+" \n WallCurrentHealth:"+ WallHealth+"\n"+
		"WallDangerLevel="+z.getDangerLevel());
		}
		else{
			labelLanes[i].setText("LANE IS DEADDD!!!!");
		}
		i++;
	}
}
public void updateTitans(){	
	int i=0;
	while(i<5){
		anchors[i].getChildren().clear();
		if(!b.getOriginalLanes().get(i).isLaneLost()){
		Lane z= b.getOriginalLanes().get(i);
		anchors[i].getChildren().clear();
		ArrayList<Titan> koko=new ArrayList<> (z.getTitans());
		
		for(int l=0;l<koko.size();l++){
			Titan phi=koko.get(l);
			Label tom=this.LabelMaker(phi);
			anchors[i].getChildren().add(tom);
			
		}
	}
		else{
			anchor.getChildren().remove(anchors[i]);
		}
		i++;
	}
}
public void TAUpdater(){
	int i=0;
	int Piercing=0;
	int Sniper=0;
	int Volley=0;
	int Trap=0;
	while (i<5){
		if(!b.getOriginalLanes().get(i).isLaneLost()){
		ArrayList<Weapon> x=b.getOriginalLanes().get(i).getWeapons();
		for(int j=0;j<x.size();j++){
			if(x.get(j) instanceof PiercingCannon  ){
				Piercing++;
			}
			if(x.get(j) instanceof SniperCannon){
				Sniper++;
			}
			if(x.get(j) instanceof VolleySpreadCannon){
				Volley++;
			}
			if(x.get(j) instanceof WallTrap){
				Trap++;
			}
			
			 	
		}
		StringBuilder WeaponText = new StringBuilder();
//		 WeaponText.append("Weapons Available \n");
		 WeaponText.append(Piercing+"XPiercing Cannon \n");
		 Piercing=0;
		 WeaponText.append(Sniper+"XSniper Weapon \n");
		 Sniper=0;
		 WeaponText.append(Volley+"XVolleyball \n");
		 Volley=0;
		 WeaponText.append(Trap+"XWallTrap \n");
		 Trap=0;
		 vivie[i].setText(WeaponText.toString());
		 vivie[i].setFont(Font.font(12));
		 
	}
		else{
			anchor.getChildren().remove(vivie[i]);
		}
		i++;
	}
	
}
public void TAsetter(TextArea ja,int x,int y){
	ja.setPrefSize(160,90);
	ja.setLayoutX(x);
	ja.setLayoutY(y);
}
public Label pureMaker(Titan x){
	Label z= new Label();
	z.setText("Pure \nhp:"+x.getCurrentHealth());
	z.setTextFill(Color.BROWN);
	BackgroundFill backgroundFill = new BackgroundFill(Color.WHITE, CornerRadii.EMPTY, null);
    Background background = new Background(backgroundFill);
    z.setBackground(background);
	z.setLayoutX(x.getDistance()*10);
	z.setPrefSize(65, 50);
	return z;
}
public Label abnormalMaker(Titan x){
	Label z= new Label();
	z.setText("Abnormal \nhp:"+x.getCurrentHealth());
	z.setTextFill(Color.BLUEVIOLET);
	BackgroundFill backgroundFill = new BackgroundFill(Color.RED, CornerRadii.EMPTY, null);
    Background background = new Background(backgroundFill);
    z.setBackground(background);
	z.setLayoutX(x.getDistance()*10);
	z.setPrefSize(80, 37);
	return z;
}
public Label colossalMaker(Titan x){
	Label z= new Label();
	z.setText("Colossal \n hp:"+x.getCurrentHealth());
	z.setTextFill(Color.RED);
	 BackgroundFill backgroundFill = new BackgroundFill(Color.LIGHTBLUE, CornerRadii.EMPTY, null);
     Background background = new Background(backgroundFill);
     z.setBackground(background);
	z.setLayoutX(x.getDistance()*10);
	z.setPrefSize(80, 100);
	return z;
}
public Label armoredMaker(Titan x){
	Label z= new Label();
	z.setText("Armored \n hp=:"+x.getCurrentHealth());
	z.setTextFill(Color.BLACK);
	BackgroundFill backgroundFill = new BackgroundFill(Color.YELLOW, CornerRadii.EMPTY, null);
    Background background = new Background(backgroundFill);
    z.setBackground(background);
	z.setLayoutX(x.getDistance()*10);
	z.setPrefSize(80, 50);
	return z;
}
public Label LabelMaker(Titan x){
	Label y= (x instanceof PureTitan)? this.pureMaker(x)
			:(x instanceof AbnormalTitan)? this.abnormalMaker(x)
					:(x instanceof ColossalTitan)?this.colossalMaker(x)
							:this.armoredMaker(x);
	return y;
}
}
