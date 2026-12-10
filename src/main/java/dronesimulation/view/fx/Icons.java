package dronesimulation.view.fx;

import javafx.scene.shape.SVGPath;

/** Small vector icons for the buttons, drawn on a 14 by 14 grid and coloured by the stylesheet. */
final class Icons {

  static final String PLAY = "M2 1 L13 7 L2 13 Z";
  static final String PAUSE = "M2 1 H5.5 V13 H2 Z M8.5 1 H12 V13 H8.5 Z";
  static final String STEP = "M1 1 L9 7 L1 13 Z M10 1 H13 V13 H10 Z";
  static final String RESET = "M7 1 A6 6 0 1 1 1.3 9 L3.3 8.4 A4 4 0 1 0 7 3 V5.5 L3 2 L7 -1.5 Z";
  static final String REPORT = "M1 13 V8 H4 V13 Z M5.5 13 V2 H8.5 V13 Z M10 13 V5 H13 V13 Z";
  static final String HELP = "M7 0 A7 7 0 1 1 6.99 0 Z M7 1.6 A5.4 5.4 0 1 0 7.01 1.6 Z"
      + " M5 5.2 C5 3.4 9 3.4 9 5.3 C9 6.6 7.6 6.8 7.6 8.2 H6.4 C6.4 6.3 7.8 6.3 7.8 5.3"
      + " C7.8 4.6 6.2 4.6 6.2 5.2 Z M6.3 9.2 H7.7 V10.6 H6.3 Z";
  static final String DICE = "M2 1 H12 A1 1 0 0 1 13 2 V12 A1 1 0 0 1 12 13 H2 A1 1 0 0 1 1 12"
      + " V2 A1 1 0 0 1 2 1 Z M4 3 A1 1 0 1 0 4.01 3 Z M10 3 A1 1 0 1 0 10.01 3 Z"
      + " M7 6 A1 1 0 1 0 7.01 6 Z M4 9 A1 1 0 1 0 4.01 9 Z M10 9 A1 1 0 1 0 10.01 9 Z";
  static final String CAMERA = "M7 2 A5 5 0 1 1 6.99 2 Z M7 4 A3 3 0 1 0 7.01 4 Z M6 -0.5 H8"
      + " V2.5 H6 Z M6 11.5 H8 V14.5 H6 Z M-0.5 6 H2.5 V8 H-0.5 Z M11.5 6 H14.5 V8 H11.5 Z";
  static final String HOME = "M7 1 L13 6.5 H11 V13 H8.5 V9 H5.5 V13 H3 V6.5 H1 Z";
  static final String MARK = "M7 0 L8.6 5.4 L14 7 L8.6 8.6 L7 14 L5.4 8.6 L0 7 L5.4 5.4 Z";
  static final String UP = "M7 2 L13 10 H1 Z";
  static final String DOWN = "M1 4 H13 L7 12 Z";
  static final String CROSS = "M2 3.4 L3.4 2 L7 5.6 L10.6 2 L12 3.4 L8.4 7 L12 10.6 L10.6 12"
      + " L7 8.4 L3.4 12 L2 10.6 L5.6 7 Z";

  private Icons() {
    // constants only
  }

  /**
   * Makes an icon node.
   *
   * @param path the SVG path, one of the constants above
   * @return the node, styled with the {@code icon} class
   */
  static SVGPath of(String path) {
    SVGPath icon = new SVGPath();
    icon.setContent(path);
    icon.getStyleClass().add("icon");
    return icon;
  }
}
