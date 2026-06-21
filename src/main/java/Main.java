import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    static class Job {
        int id;
        Process process;
        String command;
        public Job(int id, Process process, String command) {
            this.id = id;
            this.process = process;
            this.command = command;
        }
    }

    private static java.util.Map<Integer, Job> jobsMap = new java.util.HashMap<>();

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

    private static void reapJobs(java.io.PrintStream out, boolean printAlive) {
        List<Job> allJobs = new ArrayList<>(jobsMap.values());
        allJobs.sort((a, b) -> Integer.compare(a.id, b.id));
        int n = allJobs.size();
        for (int j = 0; j < n; j++) {
            Job job = allJobs.get(j);
            char marker = ' ';
            if (j == n - 1) {
                marker = '+';
            } else if (j == n - 2) {
                marker = '-';
            }
            if (job.process.isAlive()) {
                if (printAlive) {
                    out.printf("[%d]%c  %-24s%s\n", job.id, marker, "Running", job.command);
                }
            } else {
                String doneCmd = job.command;
                if (doneCmd.endsWith("&")) {
                    doneCmd = doneCmd.substring(0, doneCmd.length() - 1).trim();
                }
                out.printf("[%d]%c  %-24s%s\n", job.id, marker, "Done", doneCmd);
                jobsMap.remove(job.id);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            reapJobs(System.out, false);
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            List<String> tokensList = parseInput(input);
            boolean background = false;
            if (!tokensList.isEmpty() && tokensList.get(tokensList.size() - 1).equals("&")) {
                background = true;
                tokensList.remove(tokensList.size() - 1);
            }

            List<List<String>> pipelineTokens = new ArrayList<>();
            List<String> currentCmdTokens = new ArrayList<>();
            for (String t : tokensList) {
                if (t.equals("|")) {
                    pipelineTokens.add(currentCmdTokens);
                    currentCmdTokens = new ArrayList<>();
                } else {
                    currentCmdTokens.add(t);
                }
            }
            pipelineTokens.add(currentCmdTokens);

            if (pipelineTokens.size() > 1) {
                List<ProcessBuilder> builders = new ArrayList<>();
                boolean valid = true;
                for (List<String> rawTokens : pipelineTokens) {
                    List<String> cmdTokens = new ArrayList<>();
                    String errFile = null;
                    boolean appendErr = false;
                    for (int i = 0; i < rawTokens.size(); i++) {
                        String token = rawTokens.get(i);
                        if (token.equals("2>")) {
                            if (i + 1 < rawTokens.size()) { errFile = rawTokens.get(i + 1); appendErr = false; i++; }
                        } else if (token.equals("2>>")) {
                            if (i + 1 < rawTokens.size()) { errFile = rawTokens.get(i + 1); appendErr = true; i++; }
                        } else {
                            cmdTokens.add(token);
                        }
                    }
                    if (cmdTokens.isEmpty()) {
                        valid = false;
                        break;
                    }
                    String command = cmdTokens.get(0);
                    String path = getExecutablePath(command);
                    if (path != null) {
                        ProcessBuilder pb = new ProcessBuilder(cmdTokens);
                        pb.directory(new File(System.getProperty("user.dir")));
                        if (errFile != null) {
                            if (appendErr) {
                                pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errFile)));
                            } else {
                                pb.redirectError(new File(errFile));
                            }
                        } else {
                            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        }
                        builders.add(pb);
                    } else {
                        System.err.println(command + ": command not found");
                        valid = false;
                        break;
                    }
                }

                if (valid) {
                    try {
                        builders.get(0).redirectInput(ProcessBuilder.Redirect.INHERIT);
                        builders.get(builders.size() - 1).redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        List<Process> processes = ProcessBuilder.startPipeline(builders);
                        Process lastProcess = processes.get(processes.size() - 1);
                        if (background) {
                            int jobId = 1;
                            if (!jobsMap.isEmpty()) {
                                int maxId = 0;
                                for (Integer id : jobsMap.keySet()) {
                                    if (id > maxId) maxId = id;
                                }
                                jobId = maxId + 1;
                            }
                            jobsMap.put(jobId, new Job(jobId, lastProcess, input));
                            System.out.println("[" + jobId + "] " + lastProcess.pid());
                        } else {
                            for (Process p : processes) {
                                p.waitFor();
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("Pipeline error: " + e.getMessage());
                    }
                }
                continue;
            }

            List<String> commandTokens = new ArrayList<>();
            String outFile = null;
            String errFile = null;
            boolean appendOut = false;
            boolean appendErr = false;

            for (int i = 0; i < tokensList.size(); i++) {
                String token = tokensList.get(i);
                if (token.equals(">") || token.equals("1>")) {
                    if (i + 1 < tokensList.size()) {
                        outFile = tokensList.get(i + 1);
                        appendOut = false;
                        i++;
                    }
                } else if (token.equals(">>") || token.equals("1>>")) {
                    if (i + 1 < tokensList.size()) {
                        outFile = tokensList.get(i + 1);
                        appendOut = true;
                        i++;
                    }
                } else if (token.equals("2>")) {
                    if (i + 1 < tokensList.size()) {
                        errFile = tokensList.get(i + 1);
                        appendErr = false;
                        i++;
                    }
                } else if (token.equals("2>>")) {
                    if (i + 1 < tokensList.size()) {
                        errFile = tokensList.get(i + 1);
                        appendErr = true;
                        i++;
                    }
                } else {
                    commandTokens.add(token);
                }
            }

            if (commandTokens.isEmpty()) {
                continue;
            }

            String[] parts = commandTokens.toArray(new String[0]);
            String command = parts[0];

            java.io.PrintStream out = System.out;
            if (outFile != null) {
                File f = new File(outFile);
                if (f.getParentFile() != null) {
                    f.getParentFile().mkdirs();
                }
                out = new java.io.PrintStream(new java.io.FileOutputStream(f, appendOut));
            }

            java.io.PrintStream err = System.err;
            if (errFile != null) {
                File f = new File(errFile);
                if (f.getParentFile() != null) {
                    f.getParentFile().mkdirs();
                }
                err = new java.io.PrintStream(new java.io.FileOutputStream(f, appendErr));
            }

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
                out.println(String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length)));
            } else if (command.equals("pwd")) {
                out.println(System.getProperty("user.dir"));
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
                        err.println("cd: " + targetDir + ": No such file or directory");
                    }
                }
            } else if (command.equals("type")) {
                if (parts.length > 1) {
                    String arg = parts[1];
                    if (arg.equals("echo") || arg.equals("exit") || arg.equals("type") || arg.equals("pwd") || arg.equals("cd") || arg.equals("jobs")) {
                        out.println(arg + " is a shell builtin");
                    } else {
                        String path = getExecutablePath(arg);
                        if (path != null) {
                            out.println(arg + " is " + path);
                        } else {
                            err.println(arg + ": not found");
                        }
                    }
                }
            } else if (command.equals("jobs")) {
                reapJobs(out, true);
            } else {
                String path = getExecutablePath(command);
                if (path != null) {
                    ProcessBuilder pb = new ProcessBuilder(parts);
                    pb.directory(new File(System.getProperty("user.dir")));
                    pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                    if (outFile != null) {
                        if (appendOut) {
                            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outFile)));
                        } else {
                            pb.redirectOutput(new File(outFile));
                        }
                    } else {
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    }
                    if (errFile != null) {
                        if (appendErr) {
                            pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errFile)));
                        } else {
                            pb.redirectError(new File(errFile));
                        }
                    } else {
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }
                    try {
                        Process process = pb.start();
                        if (background) {
                            int jobId = 1;
                            if (!jobsMap.isEmpty()) {
                                int maxId = 0;
                                for (Integer id : jobsMap.keySet()) {
                                    if (id > maxId) maxId = id;
                                }
                                jobId = maxId + 1;
                            }
                            jobsMap.put(jobId, new Job(jobId, process, input));
                            System.out.println("[" + jobId + "] " + process.pid());
                        } else {
                            process.waitFor();
                        }
                    } catch (Exception e) {
                        err.println(command + ": " + e.getMessage());
                    }
                } else {
                    err.println(command + ": command not found");
                }
            }

            if (out != System.out) {
                out.close();
            }
            if (err != System.err) {
                err.close();
            }
        }
    }
}
