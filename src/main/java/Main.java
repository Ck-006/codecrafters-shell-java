import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {

    private static List<String> parseInput(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder currentToken = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inEscape = false;
        boolean inToken = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            if (inSingleQuote) {
                if (c == '\'') {
                    inSingleQuote = false;
                } else {
                    currentToken.append(c);
                }
                inToken = true;
            } else if (inDoubleQuote) {
                if (inEscape) {
                    if (c == '"' || c == '\\' || c == '$' || c == '`' || c == '\n') {
                        currentToken.append(c);
                    } else {
                        currentToken.append('\\').append(c);
                    }
                    inEscape = false;
                } else if (c == '\\') {
                    inEscape = true;
                } else if (c == '"') {
                    inDoubleQuote = false;
                } else {
                    currentToken.append(c);
                }
                inToken = true;
            } else if (inEscape) {
                currentToken.append(c);
                inEscape = false;
                inToken = true;
            } else {
                if (c == '\\') {
                    inEscape = true;
                    inToken = true;
                } else if (c == '\'') {
                    inSingleQuote = true;
                    inToken = true;
                } else if (c == '"') {
                    inDoubleQuote = true;
                    inToken = true;
                } else if (c == ' ' || c == '\t') {
                    if (inToken) {
                        tokens.add(currentToken.toString());
                        currentToken.setLength(0);
                        inToken = false;
                    }
                } else {
                    currentToken.append(c);
                    inToken = true;
                }
            }
        }

        if (inToken) {
            tokens.add(currentToken.toString());
        }

        return tokens;
    }

    private static String getExecutablePath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                Path p = Path.of(dir, command);
                if (Files.isRegularFile(p) && Files.isExecutable(p)) {
                    return p.toString();
                }
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            List<String> tokensList = parseInput(input);
            if (tokensList.isEmpty()) {
                continue;
            }
            String[] parts = tokensList.toArray(new String[0]);
            String command = parts[0];

            if (command.equals("exit")) {
                int status = 0;
                if (parts.length > 1) {
                    try {
                        status = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException e) {
                        // ignore
                    }
                }
                System.exit(status);
            } else if (command.equals("echo")) {
                System.out.println(String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length)));
            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.equals("cd")) {
                if (parts.length > 1) {
                    String targetDir = parts[1];
                    if (targetDir.startsWith("~")) {
                        targetDir = targetDir.replaceFirst("~", System.getenv("HOME"));
                    }
                    Path p = Path.of(targetDir);
                    if (!p.isAbsolute()) {
                        p = Path.of(System.getProperty("user.dir"), targetDir);
                    }
                    if (Files.isDirectory(p)) {
                        System.setProperty("user.dir", p.normalize().toAbsolutePath().toString());
                    } else {
                        System.out.println("cd: " + targetDir + ": No such file or directory");
                    }
                }
            } else if (command.equals("type")) {
                if (parts.length > 1) {
                    String arg = parts[1];
                    if (arg.equals("echo") || arg.equals("exit") || arg.equals("type") || arg.equals("pwd") || arg.equals("cd")) {
                        System.out.println(arg + " is a shell builtin");
                    } else {
                        String path = getExecutablePath(arg);
                        if (path != null) {
                            System.out.println(arg + " is " + path);
                        } else {
                            System.out.println(arg + ": not found");
                        }
                    }
                }
            } else {
                String path = getExecutablePath(command);
                if (path != null) {
                    parts[0] = path;
                    ProcessBuilder pb = new ProcessBuilder(parts);
                    pb.directory(new File(System.getProperty("user.dir")));
                    pb.inheritIO();
                    try {
                        Process process = pb.start();
                        process.waitFor();
                    } catch (Exception e) {
                        System.out.println(command + ": " + e.getMessage());
                    }
                } else {
                    System.out.println(command + ": command not found");
                }
            }
        }
    }
}
