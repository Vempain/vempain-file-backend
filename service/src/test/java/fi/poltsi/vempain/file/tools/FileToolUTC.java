package fi.poltsi.vempain.file.tools;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class FileToolUTC {

    @Test
    void computesSha256FromFileContent(@TempDir Path temporaryDirectory) throws Exception {
        var file = Files.writeString(temporaryDirectory.resolve("content.txt"), "file content");

        assertThat(FileTool.computeSha256(file.toFile())).isEqualTo("e0ac3601005dfa1864f5392aabaf7d898b1b5bab854f1acb4491bcd806b76b0c");
    }
}
