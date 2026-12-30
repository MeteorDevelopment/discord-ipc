# Discord IPC
Pure Java 16 library for interacting with locally running Discord instance without the use of JNI.  
Supports retrieving the logged-in user, setting user's activity (including buttons and parties) and joining other users.  
The library is tested on Windows, Linux and macOS.

## Gradle
```groovy
repositories {
    maven {
        url = "https://jitpack.io"
    }
}

dependencies {
    implementation "com.github.tjorgef:discord-ipc:VERSION" // Replace VERSION with a tag or commit hash
    implementation "com.google.code.gson:gson:2.8.9" // GSON is not included but required
}
```

## Examples
For examples check out `example/src/main/java/example/Main.java`.  

### Buttons
Discord allows at most 2 buttons.
```java
presence.addButton("Website", "https://example.com");
DiscordIPC.setActivity(presence);
```

### Joining
Discord doesn't allow buttons and a join secret at the same time.
```java
// Called when this user joins someone else
DiscordIPC.setOnJoin(secret -> joinServer(secret));

// Called when someone asks to join this user
DiscordIPC.setOnJoinRequest(user -> DiscordIPC.respondToJoinRequest(user.id, true));

presence.setParty("party-id", 1, 4);
presence.setJoinSecret("secret-used-to-join");
DiscordIPC.setActivity(presence);
```
Accepting every request like above is only for demonstration, normally the user should be asked first.  
Callbacks are called on the read thread. The library doesn't register a launch command, so the application has to be already running to be joined from.

### Disconnects
The error callback is called with `DiscordIPC.DISCONNECTED` when the connection is lost, for example because Discord was closed. Call `DiscordIPC.start` to connect again.  
Use `DiscordIPC.setActivity(null)` to clear the activity without disconnecting.
