package securechat.client.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

public final class ChatApplication extends Application {

    private ChatController controller;

    @Override
    public void start(Stage stage) throws Exception {

        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(
                        getClass().getResource("/ui/chat.fxml"),
                        "Arayüz dosyası bulunamadı"
                )
        );

        Scene scene = new Scene(loader.load(), 1100, 720);

        controller = loader.getController();

        scene.getStylesheets().add(
                Objects.requireNonNull(
                        getClass().getResource("/ui/style.css"),
                        "Stil dosyası bulunamadı"
                ).toExternalForm()
        );

        stage.setTitle("SecureChat");
        stage.setMinWidth(800);
        stage.setMinHeight(550);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }
}