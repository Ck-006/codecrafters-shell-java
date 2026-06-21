import java.util.Scanner;

public class Main {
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

            String[] parts = input.split(" ");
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
                if (input.length() > 4) {
                    System.out.println(input.substring(5));
                } else {
                    System.out.println();
                }
            } else if (command.equals("type")) {
                if (parts.length > 1) {
                    String arg = parts[1];
                    if (arg.equals("echo") || arg.equals("exit") || arg.equals("type")) {
                        System.out.println(arg + " is a shell builtin");
                    } else {
                        String pathEnv = System.getenv("PATH");
                        boolean found = false;
                        if (pathEnv != null) {
                            for (String dir : pathEnv.split(java.io.File.pathSeparator)) {
                                java.nio.file.Path p = java.nio.file.Path.of(dir, arg);
                                if (java.nio.file.Files.isRegularFile(p) && java.nio.file.Files.isExecutable(p)) {
                                    System.out.println(arg + " is " + p.toString());
                                    found = true;
                                    break;
                                }
                            }
                        }
                        if (!found) {
                            System.out.println(arg + ": not found");
                        }
                    }
                }
            } else {
                System.out.println(input + ": command not found");
            }
        }
    }
}
