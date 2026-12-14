package gov.nasa.worldwind.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class EGM2008Test {

    private static final float MARKER = 1.0e6f;
    private static final int N_SYNTHETIC_ROWS = 48;

    private Path syntheticFile;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws IOException {
        this.syntheticFile = tempDir.resolve("egm2008-synthetic.dat");
        ByteBuffer row = ByteBuffer.allocate(EGM2008.N_LAT_ROW_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        try (FileOutputStream out = new FileOutputStream(this.syntheticFile.toFile())) {
            for (int r = 0; r < N_SYNTHETIC_ROWS; r++) {
                row.clear();
                row.putFloat(MARKER);
                for (int c = 0; c < EGM2008.N_DATA_COLS; c++) {
                    row.putFloat(syntheticValue(r, c));
                }
                row.putFloat(MARKER);
                out.write(row.array());
            }
        }
    }

    private static float syntheticValue(int row, int col) {
        return row * 0.5f + (col % 360) * 0.01f;
    }

    @Test
    void exactGridCellLookup() throws IOException {
        EGM2008 egm = new EGM2008(syntheticFile.toString());
        assertTrue(egm.isEGMDataAvailable());

        double lat = 90.0 - 10 * EGM2008.GRID_RESOLUTION;
        double lon = 24 * EGM2008.GRID_RESOLUTION;
        float offset = egm.getOffset(lat, lon);
        assertEquals(syntheticValue(10, 24), offset, 1e-3f);
    }

    @Test
    void bilinearInterpolationBetweenCells() throws IOException {
        EGM2008 egm = new EGM2008(syntheticFile.toString());

        double lat = 90.0 - 10.5 * EGM2008.GRID_RESOLUTION;
        double lon = 20.5 * EGM2008.GRID_RESOLUTION;
        float expected = 0.25f * (syntheticValue(10, 20) + syntheticValue(10, 21)
                + syntheticValue(11, 20) + syntheticValue(11, 21));

        assertEquals(expected, egm.getOffset(lat, lon), 1e-3f);
    }

    @Test
    void antimeridianWrapNeverReadsRowMarkers() throws IOException {
        EGM2008 egm = new EGM2008(syntheticFile.toString());

        double lat = 90.0 - 5.25 * EGM2008.GRID_RESOLUTION;
        float nearZeroWest = egm.getOffset(lat, -0.01);
        float nearZeroEast = egm.getOffset(lat, 0.01);

        assertTrue(Math.abs(nearZeroWest) < 1000f, "Wrap read sentinel marker: " + nearZeroWest);
        assertTrue(Math.abs(nearZeroEast) < 1000f, "Wrap read sentinel marker: " + nearZeroEast);
    }

    @Test
    void missingDataFileReturnsUnavailableAndZero() throws IOException {
        EGM2008 egm = new EGM2008("/nonexistent/egm2008_missing.dat");
        assertFalse(egm.isEGMDataAvailable());
        assertEquals(0.0f, egm.getOffset(45.0, 9.0), 1e-6f);
    }

    @Test
    void concurrentReadsAreThreadSafe() throws Exception {
        EGM2008 egm = new EGM2008(syntheticFile.toString());
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Float>> tasks = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                final int rowIdx = 1 + (i % 40);
                final int colIdx = (i * 137) % EGM2008.N_DATA_COLS;
                tasks.add(() -> {
                    double lat = 90.0 - rowIdx * EGM2008.GRID_RESOLUTION;
                    double lon = colIdx * EGM2008.GRID_RESOLUTION;
                    return egm.getOffset(lat, lon);
                });
            }

            List<Future<Float>> futures = pool.invokeAll(tasks);
            for (int i = 0; i < futures.size(); i++) {
                int rowIdx = 1 + (i % 40);
                int colIdx = (i * 137) % EGM2008.N_DATA_COLS;
                assertEquals(syntheticValue(rowIdx, colIdx), futures.get(i).get(), 1e-3f);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
