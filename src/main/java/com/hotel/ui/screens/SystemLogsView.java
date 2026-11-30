package com.hotel.ui.screens;

import com.hotel.controller.ReservationController;
import com.hotel.model.logs.SystemLogsDao;
import com.hotel.model.logs.SystemLogs;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;
import java.util.List;

public class SystemLogsView {

    private final SystemLogsDao systemLogsDao;
    private final ReservationController reservationController;

    public SystemLogsView(SystemLogsDao systemLogsDao, ReservationController reservationController) {
        this.systemLogsDao = systemLogsDao;
        this.reservationController = reservationController;
    }

    public ScrollPane getView(){
        VBox mainLayout = new VBox(20);
        mainLayout.setStyle("-fx-background-color: #f4f6f9;");

        //header
        HBox headerBox = new HBox();
        headerBox.setAlignment(Pos.CENTER);

        Label headerLabel = new Label("Καταγραφή ενεργειών");
        headerLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #2c3e50;");

        Label descriptionLabel = new Label("Πλήρες ιστορικό δημιουργίας, τροποποίησης και ακύρωσης ενεργειών στο σύστημα");
        descriptionLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #64748b;");

        VBox header = new VBox(4,headerLabel,descriptionLabel);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button refreshBtn = new Button("Ανανέωση");
        refreshBtn.setStyle("-fx-background-color: white; -fx-border-color: #cbd5e1; -fx-border-radius: 8; " +
                "-fx-background-radius: 8; -fx-padding: 8 16; -fx-font-weight: bold; -fx-text-fill: #2c3e50; -fx-cursor: hand;");

        Button doubleBookingBtn = new Button("Δοκιμή Double Booking");
        doubleBookingBtn.setStyle("-fx-background-color: #ef4444; -fx-text-fill: white; -fx-font-weight: bold; " +
                "-fx-background-radius: 8; -fx-padding: 8 16; -fx-cursor: hand;");

        headerBox.getChildren().addAll(header, spacer, doubleBookingBtn,refreshBtn);
        headerBox.setSpacing(10);

        //πίνακας καταγραφών
        VBox tableCard = new VBox(12);
        tableCard.setPadding(new Insets(20));
        tableCard.setStyle("-fx-background-color: white; -fx-background-radius: 12; " +
                "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.06), 10, 0, 0, 4);");

        Label countLabel = new Label();
        countLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #34495e;");

        TableView<SystemLogs> tableView = new TableView<>();
        tableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tableView.setPrefHeight(480);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

        TableColumn<SystemLogs, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(cell -> new SimpleStringProperty(String.valueOf(cell.getValue().getLogId())));
        idCol.setMaxWidth(60);

        TableColumn<SystemLogs, String> dateCol = new TableColumn<>("Ημερομηνία & Ώρα");
        dateCol.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getActionCreatedAt() != null
                ? cell.getValue().getActionCreatedAt().format(formatter):"-"));
        dateCol.setPrefWidth(160);

        TableColumn<SystemLogs, String> actionCol = new TableColumn<>("Ενέργεια");
        actionCol.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getActionType()));
        actionCol.setPrefWidth(170);

        TableColumn<SystemLogs, String> descCol = new TableColumn<>("Περιγραφή");
        descCol.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getActionDescription()));
        descCol.setPrefWidth(420);



        tableView.getColumns().addAll(idCol, dateCol, actionCol, descCol);

        Runnable loadLogs = () -> {
            List<SystemLogs> logs = systemLogsDao.getSystemLogs();
            tableView.setItems(FXCollections.observableArrayList(logs));
            countLabel.setText("Σύνολο Καταγραφών: "+logs.size());
        };

        doubleBookingBtn.setOnAction(event -> {
            String result = reservationController.DoubleBookingSimulation();

            loadLogs.run();

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Έλεγχος Concurrency");
            alert.setHeaderText("Προσομοίωση Ταυτόχρονης Κράτησης (Double Booking)");
            alert.setContentText(result);
            alert.showAndWait();
        });


        loadLogs.run();
        refreshBtn.setOnAction(event -> loadLogs.run() );

        tableCard.getChildren().addAll(countLabel,tableView);
        mainLayout.getChildren().addAll(headerBox,tableCard);

        ScrollPane scrollPane = new ScrollPane(mainLayout);
        scrollPane.setFitToWidth(true);
        return scrollPane;
    }
}