import dao.DatabaseInitializer;
import ui.MainMenu;

public class Main {
    public static void main(String[] args) {
        DatabaseInitializer.initialize();
        new MainMenu().start();
    }
}
