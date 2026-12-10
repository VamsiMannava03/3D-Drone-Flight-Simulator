package dronesimulation.view.fx;

import java.io.IOException;
import java.io.InputStream;
import javafx.scene.text.Font;

/**
 * The window's two pixel fonts, bundled with the app under the SIL Open Font License (see the
 * licence files next to them): Silkscreen for headings, buttons and badges, and VT323 for
 * body text and numbers. The stylesheet names them; canvases get them from here.
 */
final class PixelFonts {

  /** The family name of the heading font. */
  static final String HEADING = "Silkscreen";
  /** The family name of the body font. */
  static final String BODY = "VT323";

  private static final String[] FILES = {
      "fonts/Silkscreen-Regular.ttf", "fonts/Silkscreen-Bold.ttf", "fonts/VT323-Regular.ttf"};

  private static boolean loaded;

  private PixelFonts() {
  }

  /**
   * Makes the fonts known to JavaFX, once, before the stylesheet uses them. A font that cannot
   * be read is skipped, and the window falls back to the system font for it.
   */
  static synchronized void load() {
    if (loaded) {
      return;
    }
    loaded = true;
    for (String file : FILES) {
      try (InputStream in = PixelFonts.class.getResourceAsStream(file)) {
        if (in != null) {
          Font.loadFont(in, 12);
        }
      } catch (IOException e) {
        // keep going: the system font stands in for this one
      }
    }
  }

  /**
   * Returns the body font at a size, for text drawn on a canvas.
   *
   * @param size the size in pixels
   * @return the font
   */
  static Font body(double size) {
    load();
    return Font.font(BODY, size);
  }

  /**
   * Returns the heading font at a size, for text drawn on a canvas.
   *
   * @param size the size in pixels
   * @return the font
   */
  static Font heading(double size) {
    load();
    return Font.font(HEADING, size);
  }
}
