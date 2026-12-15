package dronesimulation.view.scene;

/**
 * A camera that circles a target point: drag to orbit, scroll to zoom, right-drag to pan, and it
 * can smoothly follow a moving drone. World z is up.
 */
public class OrbitCamera {

  /** Lowest camera angle above the horizon, in radians. */
  public static final double MIN_PITCH = Math.toRadians(4);
  /** Highest camera angle, in radians (just short of straight down). */
  public static final double MAX_PITCH = Math.toRadians(88);
  /** Closest zoom, in m. */
  public static final double MIN_DISTANCE = 3;
  /** Farthest zoom, in m. */
  public static final double MAX_DISTANCE = 900;
  /** How quickly a glide closes the gap, per s. */
  public static final double GLIDE_RATE = 3;

  private final double[] target;
  private double yaw;
  private double pitch;
  private double distance;
  private double[] goalTarget;
  private double goalDistance = Double.NaN;
  private double goalPitch = Double.NaN;

  /**
   * Creates a camera.
   *
   * @param target the point to look at {x, y, z}
   * @param yaw the compass angle of the camera around the target, in radians
   * @param pitch the angle above the horizon, in radians
   * @param distance the distance from the target, in m
   */
  public OrbitCamera(double[] target, double yaw, double pitch, double distance) {
    this.target = target.clone();
    this.yaw = yaw;
    this.pitch = clamp(pitch, MIN_PITCH, MAX_PITCH);
    this.distance = clamp(distance, MIN_DISTANCE, MAX_DISTANCE);
  }

  /**
   * Returns the camera position.
   *
   * @return {x, y, z}
   */
  public double[] eye() {
    double horizontal = distance * Math.cos(pitch);
    return new double[] {
        target[0] + horizontal * Math.cos(yaw),
        target[1] + horizontal * Math.sin(yaw),
        target[2] + distance * Math.sin(pitch)
    };
  }

  /**
   * Returns the point looked at.
   *
   * @return a copy of {x, y, z}
   */
  public double[] target() {
    return target.clone();
  }

  /**
   * Returns the view matrix.
   *
   * @return the matrix
   */
  public float[] viewMatrix() {
    return Mat4.lookAt(eye(), target, new double[] {0, 0, 1});
  }

  /**
   * Rotates around the target.
   *
   * @param deltaYaw change in compass angle, in radians
   * @param deltaPitch change in height angle, in radians
   */
  public void orbit(double deltaYaw, double deltaPitch) {
    goalPitch = Double.NaN; // the user's hand wins over a glide
    yaw += deltaYaw;
    pitch = clamp(pitch + deltaPitch, MIN_PITCH, MAX_PITCH);
  }

  /**
   * Zooms in (positive steps) or out (negative steps), by 12% per step.
   *
   * @param steps scroll steps
   */
  public void zoom(double steps) {
    goalDistance = Double.NaN;
    distance = clamp(distance * Math.pow(0.88, steps), MIN_DISTANCE, MAX_DISTANCE);
  }

  /**
   * Slides the target across the ground, relative to the way the camera faces, so the ground
   * follows the mouse on both axes.
   *
   * @param right screen-right mouse movement, in pixels
   * @param down screen-down mouse movement, in pixels
   */
  public void pan(double right, double down) {
    goalTarget = null;
    double speed = distance * 0.0015;
    double fx = -Math.cos(yaw);
    double fy = -Math.sin(yaw);
    double leftX = -fy;
    double leftY = fx;
    target[0] += (leftX * right + fx * down) * speed;
    target[1] += (leftY * right + fy * down) * speed;
  }

  /**
   * Moves the target smoothly toward a point, for following a drone.
   *
   * @param point the point to follow {x, y, z}
   * @param dt the real time since the last frame, in s
   */
  public void follow(double[] point, double dt) {
    follow(point, dt, 6);
  }

  /**
   * Moves the target toward a point at a chosen pace: the gap shrinks by e every 1/rate s, so a
   * lower rate trails more softly behind a drone.
   *
   * @param point the point to follow {x, y, z}
   * @param dt the real time since the last frame, in s
   * @param rate how quickly the gap closes, per s
   */
  public void follow(double[] point, double dt, double rate) {
    goalTarget = null; // following takes over where the camera looks
    ease(target, point, 1 - Math.exp(-dt * rate));
  }

  /**
   * Starts a smooth glide toward a new view, carried out by {@link #glide(double)} frame by
   * frame. Orbiting, zooming or panning by hand stops the part of the glide it touches.
   *
   * @param point the new target {x, y, z}, or null to keep where the camera looks
   * @param newDistance the new distance, in m, or NaN to keep it
   * @param newPitch the new height angle, in radians, or NaN to keep it
   */
  public void glideTo(double[] point, double newDistance, double newPitch) {
    goalTarget = point == null ? null : point.clone();
    goalDistance = Double.isNaN(newDistance) ? Double.NaN
        : clamp(newDistance, MIN_DISTANCE, MAX_DISTANCE);
    goalPitch = Double.isNaN(newPitch) ? Double.NaN : clamp(newPitch, MIN_PITCH, MAX_PITCH);
  }

  /**
   * Carries a glide on for one frame; the view settles in about a second.
   *
   * @param dt the real time since the last frame, in s
   */
  public void glide(double dt) {
    double k = 1 - Math.exp(-dt * GLIDE_RATE);
    if (goalTarget != null) {
      ease(target, goalTarget, k);
      if (Math.abs(goalTarget[0] - target[0]) + Math.abs(goalTarget[1] - target[1])
          + Math.abs(goalTarget[2] - target[2]) < 0.01) {
        goalTarget = null;
      }
    }
    if (!Double.isNaN(goalDistance)) {
      distance += (goalDistance - distance) * k;
      if (Math.abs(goalDistance - distance) < 0.01) {
        goalDistance = Double.NaN;
      }
    }
    if (!Double.isNaN(goalPitch)) {
      pitch += (goalPitch - pitch) * k;
      if (Math.abs(goalPitch - pitch) < 1e-4) {
        goalPitch = Double.NaN;
      }
    }
  }

  /**
   * Tells whether a glide is still on its way.
   *
   * @return true while gliding
   */
  public boolean gliding() {
    return goalTarget != null || !Double.isNaN(goalDistance) || !Double.isNaN(goalPitch);
  }

  private static void ease(double[] from, double[] to, double k) {
    for (int i = 0; i < 3; i++) {
      from[i] += (to[i] - from[i]) * k;
    }
  }

  /**
   * Jumps to a new view.
   *
   * @param point the new target {x, y, z}
   * @param newDistance the new distance, in m
   */
  public void moveTo(double[] point, double newDistance) {
    glideTo(null, Double.NaN, Double.NaN);
    System.arraycopy(point, 0, target, 0, 3);
    distance = clamp(newDistance, MIN_DISTANCE, MAX_DISTANCE);
  }

  /**
   * Returns the distance to the target.
   *
   * @return the distance in m
   */
  public double getDistance() {
    return distance;
  }

  /**
   * Returns the height angle.
   *
   * @return the pitch in radians
   */
  public double getPitch() {
    return pitch;
  }

  private static double clamp(double v, double lo, double hi) {
    return Math.max(lo, Math.min(hi, v));
  }
}
