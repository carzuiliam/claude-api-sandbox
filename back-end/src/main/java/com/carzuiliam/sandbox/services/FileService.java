package com.carzuiliam.sandbox.services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.anthropic.core.JsonValue;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// Runs text editor tool calls (text_editor_20250728) inside the workspace folder.
@Service
public class FileService {

    private final Path workspace;

    public FileService(@Value("${claude.workspace}") String workspace) {
        this.workspace = Path.of(workspace).toAbsolutePath().normalize();
    }

    public String runEditorCommand(JsonValue rawInput) throws IOException {
        EditorInput input = rawInput.convert(EditorInput.class);
        Path root = getRoot();
        Path target = resolveInRoot(root, input.path());

        return switch (Objects.toString(input.command(), "")) {
            case "view" -> view(root, target, input);
            case "create" -> create(target, input);
            case "str_replace" -> strReplace(target, input);
            case "insert" -> insert(target, input);
            default -> throw new IllegalArgumentException("Unknown command: %s.".formatted(input.command()));
        };
    }

    private Path getRoot() throws IOException {
        Files.createDirectories(workspace);

        return workspace.toRealPath();
    }

    // Resolves a model-supplied path inside the root and rejects anything that escapes it.
    private Path resolveInRoot(Path root, String inputPath) throws IOException {
        if (!StringUtils.hasText(inputPath)) {
            throw new IllegalArgumentException("The path is required.");
        }

        Path resolved = root.resolve(inputPath.replaceFirst("^[/\\\\]+", "")).normalize();

        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("The path %s is outside the workspace.".formatted(inputPath));
        }

        // Follows symlinks of the deepest existing ancestor so a link can't point outside the root.
        Path existing = resolved;

        while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
            existing = existing.getParent();
        }

        if (!existing.toRealPath().startsWith(root)) {
            throw new IllegalArgumentException("The path %s is outside the workspace.".formatted(inputPath));
        }

        return resolved;
    }

    // Shows a path relative to the root, the way Claude refers to it.
    private String display(Path root, Path target) {
        return "/" + root.relativize(target).toString().replace('\\', '/');
    }

    // Lists a directory up to two levels deep, skipping hidden entries.
    private List<String> listDirectory(Path root, Path dir, int depth) throws IOException {
        List<Path> entries;

        try (Stream<Path> stream = Files.list(dir)) {
            entries = stream
                    .filter(entry -> !entry.getFileName().toString().startsWith("."))
                    .sorted()
                    .toList();
        }

        List<String> lines = new ArrayList<>();

        for (Path entry : entries) {
            boolean directory = Files.isDirectory(entry);

            lines.add(display(root, entry) + (directory ? "/" : ""));

            if (directory && depth < 1) {
                lines.addAll(listDirectory(root, entry, depth + 1));
            }
        }

        return lines;
    }

    private String view(Path root, Path target, EditorInput input) throws IOException {
        if (!Files.exists(target)) {
            throw new IllegalArgumentException("The path %s does not exist.".formatted(input.path()));
        }

        if (Files.isDirectory(target)) {
            List<String> lines = listDirectory(root, target, 0);

            return lines.isEmpty() ? "The directory %s is empty.".formatted(input.path()) : String.join("\n", lines);
        }

        List<String> lines = splitLines(Files.readString(target));
        int start = 1;
        int end = lines.size();

        if (input.viewRange() != null) {
            if (input.viewRange().size() != 2) {
                throw new IllegalArgumentException("The view_range must have two numbers.");
            }

            start = input.viewRange().get(0);
            end = input.viewRange().get(1) == -1 ? lines.size() : input.viewRange().get(1);

            if (start < 1 || start > lines.size() || end < start || end > lines.size()) {
                throw new IllegalArgumentException("Invalid view_range %s: the file has %d lines."
                        .formatted(input.viewRange(), lines.size()));
            }
        }

        return IntStream.rangeClosed(start, end)
                .mapToObj(line -> "%d: %s".formatted(line, lines.get(line - 1)))
                .collect(Collectors.joining("\n"));
    }

    private String create(Path target, EditorInput input) throws IOException {
        if (input.fileText() == null) {
            throw new IllegalArgumentException("The file_text is required for create.");
        }

        // Keeps the previous version when overwriting, as the tool docs recommend.
        if (Files.exists(target)) {
            Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }

        Files.createDirectories(target.getParent());
        Files.writeString(target, input.fileText());

        return "File %s created.".formatted(input.path());
    }

    private String readExistingFile(Path target, EditorInput input) throws IOException {
        if (!Files.isRegularFile(target)) {
            throw new IllegalArgumentException("The file %s does not exist.".formatted(input.path()));
        }

        return Files.readString(target);
    }

    private String strReplace(Path target, EditorInput input) throws IOException {
        if (!StringUtils.hasLength(input.oldStr())) {
            throw new IllegalArgumentException("The old_str is required for str_replace.");
        }

        String text = readExistingFile(target, input);
        int matches = countMatches(text, input.oldStr());

        if (matches == 0) {
            throw new IllegalArgumentException("No match for old_str in %s. Check the exact text, including whitespace."
                    .formatted(input.path()));
        }

        if (matches > 1) {
            throw new IllegalArgumentException("Found %d matches for old_str in %s. Add more context to make it unique."
                    .formatted(matches, input.path()));
        }

        Files.writeString(target, text.replace(input.oldStr(), Objects.toString(input.newStr(), "")));

        return "File %s edited.".formatted(input.path());
    }

    private String insert(Path target, EditorInput input) throws IOException {
        // Older tool versions sent the text as new_str.
        String insertText = input.insertText() != null ? input.insertText() : input.newStr();

        if (insertText == null || input.insertLine() == null) {
            throw new IllegalArgumentException("The insert_line and insert_text are required for insert.");
        }

        List<String> lines = new ArrayList<>(splitLines(readExistingFile(target, input)));

        if (input.insertLine() < 0 || input.insertLine() > lines.size()) {
            throw new IllegalArgumentException("Invalid insert_line %d: the file has %d lines."
                    .formatted(input.insertLine(), lines.size()));
        }

        lines.addAll(input.insertLine(), splitLines(insertText));
        Files.writeString(target, String.join("\n", lines));

        return "Text inserted after line %d of %s.".formatted(input.insertLine(), input.path());
    }

    private List<String> splitLines(String text) {
        return Arrays.asList(text.split("\n", -1));
    }

    private int countMatches(String text, String search) {
        int matches = 0;

        for (int index = text.indexOf(search); index >= 0; index = text.indexOf(search, index + search.length())) {
            matches++;
        }

        return matches;
    }

    // Input of a text editor tool call, as Claude sends it.
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record EditorInput(
            @JsonProperty("command") String command,
            @JsonProperty("path") String path,
            @JsonProperty("view_range") List<Integer> viewRange,
            @JsonProperty("file_text") String fileText,
            @JsonProperty("old_str") String oldStr,
            @JsonProperty("new_str") String newStr,
            @JsonProperty("insert_line") Integer insertLine,
            @JsonProperty("insert_text") String insertText
    ) {
    }
}
