package game.gui;

import java.io.IOException;

import game.engine.Battle;
import game.engine.exceptions.InsufficientResourcesException;
import game.engine.exceptions.InvalidLaneException;
import game.engine.lanes.Lane;
import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

public class Animation extends Application implements  EventHandler<ActionEvent>{

	Scene random;
	Scene random2;
	Button button1;
	Scene scene;
	Battle beka;
	Scene sta;
	Stage primaryStage=new Stage(); 
	RadioButton rb1;
	RadioButton rb2;
	Button Instrutions;
    private Button[] shop= new Button[4];
    Button pass;
    Boolean easy;
    EasyScene stage1;
    HardScene stage2;
    StartScene alpha;
    RadioButton[] lanechoices;
    Button AI=new Button();
	public void start(Stage primaryStage) throws Exception {
		 StartScene alpha= new StartScene();
		  scene = new Scene(alpha.placeUIComponents());
		 random=scene;
		 button1=alpha.getButton1();
		 rb1=alpha.getRb1();
		 rb2=alpha.getRb2();
		 button1.setOnAction(this);
		 Instrutions =alpha.getInstruc();
		 Instrutions.setOnAction(this);
	        // Set the scene to the stage and show it
		 primaryStage.setTitle("Attack On Titan");
	        primaryStage.setScene(scene);
	        primaryStage.show();
	}
	
	  public static void main(String[] args) {
	        // Launch the application
	        launch(args);
	    }

	

	@Override
	public void handle(ActionEvent event) {
	    if(event.getSource()==Instrutions){
	    	String x = new String("INSTRUCTIONS");
	    	String y =new String("its a nonwinning game you die if all of your laned has died \n, you could purchase or pass ur turn every turn,\n you must have enough resourses to buy weapon moreover \n you should choose the lane before purchasing then \n u cant purchase weapon in a dead lane last but not least \n every turn aa titan is released and35 and every turndivisble by 5 it doubles");
	    	this.displayAlert(x, y);
		
	}
		if(event.getSource()==button1&&rb1.isSelected()){
			try {
				beka= new Battle(1,0,90,3,250);
				
			} catch (IOException e) {
				/*AlertBox*/
			}
			 EasyScene beta = new EasyScene(beka);
	            Scene scene = new Scene(beta.placeUIComponents());
	            random2=scene;
	            Stage stage = (Stage) button1.getScene().getWindow(); // Get the current stage
	            stage.setScene(scene);
	            stage.show();
	            this.primaryStage=stage;
	            shop=new Button[4];
	            shop=beta.getShop();
	            pass=beta.getPass();
	            AI=beta.getAI();
	            this.AI=AI;
	            AI.setOnAction(this);
			    for(int i=0;i<4;i++){
			    	shop[i].setOnAction(this);
			    }
			    pass.setOnAction(this);
			    easy=true;
			    stage1=beta;
			    lanechoices= new RadioButton[3];
			    lanechoices=beta.getLabelchoice();
		}
		else{
			if(event.getSource()==button1&&rb2.isSelected()){
				try {
					beka= new Battle(1,0,90,5,125);
					
				} catch (IOException e) {
					/*AlertBox*/
				}
				 HardScene beta = new HardScene(beka);
		            Scene scene = new Scene(beta.placeUIComponents());
		            random2=scene;
		            Stage stage = (Stage) button1.getScene().getWindow(); // Get the current stage
		            stage.setScene(scene);
		            stage.show();
		            this.primaryStage=stage;
		            shop=beta.getShop();
		            pass=beta.getPass();
		            AI=beta.getAI();
		            this.AI=AI;
		            AI.setOnAction(this);
				    for(int i=0;i<4;i++){
				    	shop[i].setOnAction(this);
				    }
				    shop[1].setOnAction(this);
				    pass.setOnAction(this);
				    easy=false;
				    stage2=beta;
				    lanechoices= new RadioButton[5];
				    lanechoices=beta.getLabeChoices();
			}
		}
       if(event.getSource()==pass&&easy){
    	   beka.passTurn();
    	   if(!beka.isGameOver()){
    	  stage1.updateAll(beka);
    	   }
    	   else{
    		   String z= "GAME OVER "	;
				String k="You LOST HAHAHA \n YOUR SCORE IS: "+beka.getScore();
				this.GameOver(z, k);  
    	   }
       }
       if(event.getSource()==pass&&this.easy!=true){
    	   beka.passTurn();
    	   if(!beka.isGameOver()){
    	  stage2.updateAll(beka);
    	   }
    	   else{
    		   String z= "GAME OVER "	;
				String k="You LOST HAHAHA \n YOUR SCORE IS: "+beka.getScore();
				this.GameOver(z, k);
    	   }
       }
      for(int i=0;i<shop.length;i++){
    	  if(event.getSource()==shop[i]){
    		  
    		  for(int j=0;j<lanechoices.length;j++){
    			  if(lanechoices[j].isSelected()){
    				  Lane mama=beka.getOriginalLanes().get(j);
    				  try {
						beka.purchaseWeapon(i+1, mama);
						}
					 catch (InsufficientResourcesException e) {
						// TODO Auto-generated catch block
						displayAlert("NOT ENOUGH RESOURCES!!","the weapon you dont have enought resources for it");
					}
    				 catch(InvalidLaneException e){
    					displayAlert("INVALID LANE!!!","The lane you choosed is dead :(");
    				 }
    					if(beka.isGameOver()){
    						String z= "GAME OVER "	;
    						String k="You LOST HAHAHA \n YOUR SCORE IS: "+beka.getScore();
    						this.GameOver(z, k);
    						}
    						else{
    						if(easy){
    							stage1.updateAll(beka);
    						}
    						else{
    							stage2.updateAll(beka);
    						}
    			  }
    		  }
    	  }
      }
      
}
      if(event.getSource()==this.AI&&this.easy){
    	  try {
			beka.AiMovement();
			if(!beka.isGameOver()){
		    	  stage1.updateAll(beka);
		    	   }
		    	   else{
		    		   String z= "GAME OVER "	;
						String k="You LOST HAHAHA \n YOUR SCORE IS: "+beka.getScore();
						this.GameOver(z, k);
		    	   }
			
		}  catch (InsufficientResourcesException e) {
			// TODO Auto-generated catch block
			displayAlert("NOT ENOUGH RESOURCES!!","the weapon you dont have enought resources for it");
		}
		 catch(InvalidLaneException e){
			displayAlert("INVALID LANE!!!","The lane you choosed is dead :(");
		 } catch (IOException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		}
      }
      if(event.getSource()==this.AI&&!this.easy){
    	  try {
			beka.AiMovement();
			if(!beka.isGameOver()){
		    	  stage2.updateAll(beka);
		    	   }
		    	   else{
		    		   String z= "GAME OVER "	;
						String k="You LOST HAHAHA \n YOUR SCORE IS: "+beka.getScore();
						this.GameOver(z, k);
		    	   }
			
		}  catch (InsufficientResourcesException e) {
			// TODO Auto-generated catch block
			displayAlert("NOT ENOUGH RESOURCES!!","the weapon you dont have enought resources for it");
		}
		 catch(InvalidLaneException e){
			displayAlert("INVALID LANE!!!","The lane you choosed is dead :(");
		 } catch (IOException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		}
      }
	}
	 private void displayAlert(String title, String message) {
	        Stage alertStage = new Stage();
	        alertStage.setTitle(title);

	        Label label = new Label(message);
	        Button closeButton = new Button("Continue playing");
	        closeButton.setOnAction(event -> alertStage.close());

	        BorderPane pane = new BorderPane();
	        pane.setTop(label);
	        pane.setBottom(closeButton);

	        Scene scene = new Scene(pane, 500, 500);
	        alertStage.setScene(scene);
	        alertStage.show();
	    }
	 private void GameOver(String title, String message) {
	        Stage alertStage = new Stage();
	        alertStage.setTitle(title);
	        

	        Label label = new Label(message);
	        Button closeButton = new Button("Return to start page");
	        closeButton.setOnAction(event ->{
	        	alertStage.close();
	        	 
	   		    this.primaryStage.close();
	   	        primaryStage.setScene(random);
	   	        primaryStage.show();
	        	
	        	
	        });

	        BorderPane pane = new BorderPane();
	        pane.setTop(label);
	        pane.setCenter(closeButton);

	        Scene scene = new Scene(pane, 500, 100);
	        alertStage.setScene(scene);
	        alertStage.show();
	    }

}
