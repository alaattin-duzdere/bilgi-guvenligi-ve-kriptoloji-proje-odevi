package securechat.client.ui.component;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

public final class SecureChatLogo extends Canvas {

    public SecureChatLogo() {
        this(36, false);
    }

    public SecureChatLogo(double size, boolean background) {
        super(size, size);
        draw(size, background);
    }

    private void draw(double size, boolean background) {
        GraphicsContext gc = getGraphicsContext2D();

        gc.save();
        gc.scale(size / 64.0, size / 64.0);

        if (background) {
            gc.setFill(Color.web("#171719"));
            gc.fillRoundRect(0, 0, 64, 64, 15, 15);

            gc.translate(6.4, 6.4);
            gc.scale(0.8, 0.8);
        }

        gc.setStroke(Color.WHITE);
        gc.setLineWidth(7);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        gc.setLineCap(StrokeLineCap.ROUND);

        // S harfinin üst bölümü
        gc.beginPath();
        gc.moveTo(53, 19);
        gc.lineTo(32, 4);
        gc.lineTo(9, 21);
        gc.lineTo(32, 38);
        gc.stroke();

        // S harfinin alt bölümü
        gc.beginPath();
        gc.moveTo(11, 45);
        gc.lineTo(32, 60);
        gc.lineTo(55, 43);
        gc.lineTo(32, 26);
        gc.stroke();

        gc.restore();
    }

    public static Image createIcon(int size) {
        SecureChatLogo logo = new SecureChatLogo(size, true);

        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);

        return logo.snapshot(parameters, null);
    }
}