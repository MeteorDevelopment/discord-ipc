package meteordevelopment.discordipc;

/** What is shown in front of the application's name, for example "Listening to" */
public enum ActivityType {
    Playing(0),
    Listening(2),
    Watching(3),
    Competing(5);

    public final int id;

    ActivityType(int id) {
        this.id = id;
    }
}
