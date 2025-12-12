import java.awt.Color;

/**
 * ImageApp:
 *  - Recolors an image (tint, negative, grayscale)
 *  - Rotates an image (180, 90 CW, 90 CCW) using matrix multiplication
 *  - Overlays a smaller image onto a larger one (solid + blended, with background removed)
 */
public class ImageApp {

    /** Multiply a 3x3 matrix by a 3x1 vector, returning an int[3] (rounded). */
    public static int[] matVec3(double[][] M, int[] v) {
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            double sum = 0;
            for (int j = 0; j < 3; j++) {
                sum += M[i][j] * v[j];
            }
            out[i] = (int) Math.round(sum);
        }
        return out;
    }

    /** Multiply a 4x4 matrix by a 4x1 vector, returning an int[4] (rounded). */
    public static int[] matVec4(double[][] M, int[] v) {
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            double sum = 0;
            for (int j = 0; j < 4; j++) {
                sum += M[i][j] * v[j];
            }
            out[i] = (int) Math.round(sum);
        }
        return out;
    }

    /** Clamp a color channel into the valid [0, 255] range. */
    private static int clamp(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 255) {
            return 255;
        }
        return value;
    }

    /**
     * Apply a 4x4 color transformation matrix to an image.
     * Matrix acts on [R, G, B, 1]^T.
     */
    private static Picture applyColorMatrix(String filename, double[][] matrix4x4) {
        Picture result = new Picture(filename);
        Pixel[][] pixels = result.getPixels2D();

        for (Pixel[] row : pixels) {
            for (Pixel p : row) {
                int[] rgb1 = {p.getRed(), p.getGreen(), p.getBlue(), 1};
                int[] out = matVec4(matrix4x4, rgb1);

                p.setRed(clamp(out[0]));
                p.setGreen(clamp(out[1]));
                p.setBlue(clamp(out[2]));
            }
        }

        return result;
    }

    /**
     * Create a grayscale version of the image using a 3x3 matrix
     * that averages the RGB components.
     */
    private static Picture createGrayscale(String filename) {
        Picture result = new Picture(filename);
        Pixel[][] pixels = result.getPixels2D();

        double[][] GRAY = {
            {1 / 3.0, 1 / 3.0, 1 / 3.0},
            {1 / 3.0, 1 / 3.0, 1 / 3.0},
            {1 / 3.0, 1 / 3.0, 1 / 3.0}
        };

        for (Pixel[] row : pixels) {
            for (Pixel p : row) {
                int[] rgb = {p.getRed(), p.getGreen(), p.getBlue()};
                int[] out = matVec3(GRAY, rgb);

                p.setRed(clamp(out[0]));
                p.setGreen(clamp(out[1]));
                p.setBlue(clamp(out[2]));
            }
        }

        return result;
    }

    /**
     * Generic helper: rotate using a 3x3 transformation matrix on (row, col, 1).
     * Returns a new Picture with the given number of rows and cols.
     */
    private static Picture rotateWithMatrix(Picture original,
                                            double[][] transform,
                                            int newRows,
                                            int newCols) {
        Picture rotated = new Picture(newCols, newRows); // width, height
        Pixel[][] src = original.getPixels2D();
        Pixel[][] dst = rotated.getPixels2D();

        int rows = src.length;
        int cols = src[0].length;

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int[] pos = {r, c, 1};
                int[] out = matVec3(transform, pos);
                int nr = out[0];
                int nc = out[1];

                if (nr >= 0 && nr < newRows && nc >= 0 && nc < newCols) {
                    dst[nr][nc].setColor(src[r][c].getColor());
                }
            }
        }

        return rotated;
    }

    /** Rotate 180 degrees using matrix multiplication. */
    private static Picture rotate180(Picture original) {
        Pixel[][] src = original.getPixels2D();
        int rows = src.length;
        int cols = src[0].length;

        double[][] R180 = {
            {-1, 0, rows - 1},
            {0, -1, cols - 1},
            {0, 0, 1}
        };

        return rotateWithMatrix(original, R180, rows, cols);
    }

    /** Rotate 90 degrees clockwise using matrix multiplication. */
    private static Picture rotate90Clockwise(Picture original) {
        Pixel[][] src = original.getPixels2D();
        int rows = src.length;
        int cols = src[0].length;

        // (r', c') = (c, rows - 1 - r)
        double[][] R90CW = {
            {0, 1, 0},
            {-1, 0, rows - 1},
            {0, 0, 1}
        };

        int newRows = cols;
        int newCols = rows;
        return rotateWithMatrix(original, R90CW, newRows, newCols);
    }

    /** Rotate 90 degrees counterclockwise using matrix multiplication. */
    private static Picture rotate90Counterclockwise(Picture original) {
        Pixel[][] src = original.getPixels2D();
        int rows = src.length;
        int cols = src[0].length;

        // (r', c') = (cols - 1 - c, r)
        double[][] R90CCW = {
            {0, -1, cols - 1},
            {1, 0, 0},
            {0, 0, 1}
        };

        int newRows = cols;
        int newCols = rows;
        return rotateWithMatrix(original, R90CCW, newRows, newCols);
    }

    /**
     * Overlay a small image on top of a large image.
     * If blend is false: replace large pixel color with small pixel color.
     * If blend is true: average the small and large pixel colors.
     * White pixels in the small image (near background) are skipped.
     */
    private static void overlaySmallOnLarge(Picture largeImg,
                                            Picture smallImg,
                                            int startRow,
                                            int startCol,
                                            int whiteThreshold,
                                            boolean blend) {
        Pixel[][] largePixels = largeImg.getPixels2D();
        Pixel[][] smallPixels = smallImg.getPixels2D();

        int largeRows = largePixels.length;
        int largeCols = largePixels[0].length;

        for (int r = 0; r < smallPixels.length; r++) {
            for (int c = 0; c < smallPixels[0].length; c++) {
                int lr = startRow + r;
                int lc = startCol + c;

                // skip if placement is outside the large image
                if (lr < 0 || lr >= largeRows || lc < 0 || lc >= largeCols) {
                    continue;
                }

                Color smallColor = smallPixels[r][c].getColor();

                // treat near-white as background and skip it
                if (smallColor.getRed() >= whiteThreshold
                        && smallColor.getGreen() >= whiteThreshold
                        && smallColor.getBlue() >= whiteThreshold) {
                    continue;
                }

                Pixel largePixel = largePixels[lr][lc];

                if (!blend) {
                    // solid paste: completely use the small image colors
                    largePixel.setColor(smallColor);
                } else {
                    // blended paste: mix small + large colors
                    Color largeColor = largePixel.getColor();
                    int rBlend = (largeColor.getRed() + smallColor.getRed()) / 2;
                    int gBlend = (largeColor.getGreen() + smallColor.getGreen()) / 2;
                    int bBlend = (largeColor.getBlue() + smallColor.getBlue()) / 2;

                    largePixel.setColor(new Color(rBlend, gBlend, bBlend));
                }
            }
        }
    }

    public static void main(String[] args) {

        // Use any file from the lib folder
        String pictureFile = "lib/beach.jpg";

        // Original image for reference and rotations
        Picture original = new Picture(pictureFile);
        Pixel[][] origPixels = original.getPixels2D();
        System.out.println("Top-left pixel color: " + origPixels[0][0].getColor());
        original.explore();

        // ------------------------------------------------------------
        // Recoloring (Image #1): apply a tint via a 4x4 color matrix
        // ------------------------------------------------------------
        double[][] RECOLOR = {
            // newR, newG, newB, bias
            {1.2, 0, 0, 20},   // emphasize red channel slightly
            {0, 0.85, 0, 0},   // slightly reduce green
            {0, 0, 0.6, 0},    // tone down blue
            {0, 0, 0, 1}
        };

        Picture recoloredImg = applyColorMatrix(pictureFile, RECOLOR);
        recoloredImg.explore();

        // ------------------------------------------------------------
        // Negative (Image #2): photographic negative using a 4x4 matrix
        // ------------------------------------------------------------
        double[][] NEG = {
            {-1, 0, 0, 255},   // newR = 255 - R
            {0, -1, 0, 255},   // newG = 255 - G
            {0, 0, -1, 255},   // newB = 255 - B
            {0, 0, 0, 1}
        };

        Picture negImg = applyColorMatrix(pictureFile, NEG);
        negImg.explore();

        // ------------------------------------------------------------
        // Grayscale (Image #3): average of R, G, B using a 3x3 matrix
        // ------------------------------------------------------------
        Picture grayscaleImg = createGrayscale(pictureFile);
        grayscaleImg.explore();

        // ------------------------------------------------------------
        // Rotations (Image #4, #5, #6) using matrix multiplication
        // ------------------------------------------------------------
        // 180 degree rotation
        Picture rotated180 = rotate180(original);
        rotated180.explore();

        // 90 degrees clockwise
        Picture rotated90CW = rotate90Clockwise(original);
        rotated90CW.explore();

        // 90 degrees counterclockwise
        Picture rotated90CCW = rotate90Counterclockwise(original);
        rotated90CCW.explore();

        // ------------------------------------------------------------
        // Overlay small image on top of large image
        // 1) solid paste with background removed
        // 2) blended paste with background removed
        // ------------------------------------------------------------
        String smallFile = "lib2/balloon.png"; // update if needed

        Picture largeSolid = new Picture(pictureFile);
        Picture largeBlended = new Picture(pictureFile);
        Picture smallImg = new Picture(smallFile);

        int startRow = 20;
        int startCol = 30;
        int whiteThreshold = 250; // treat near-white as background

        // Solid overlay: fully replace large pixels with small pixels (no blending)
        overlaySmallOnLarge(largeSolid, smallImg, startRow, startCol, whiteThreshold, false);
        largeSolid.explore();

        // Blended overlay: average large and small colors where small is not background
        overlaySmallOnLarge(largeBlended, smallImg, startRow, startCol, whiteThreshold, true);
        largeBlended.explore();

        // (Optional) simple unit-check style tests for matVec3/matVec4 can go here if desired.
    }
}
