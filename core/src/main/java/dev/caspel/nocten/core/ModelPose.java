package dev.caspel.nocten.core;

/**
 * The pose of the player in the inventory portal: the part you can turn with a drag, the slow breathing and the head
 * that looks after the pointer. Pure maths (no Minecraft types), so it is unit tested and shared by every loader.
 *
 * <p>Angles are degrees. A drag spins the body directly. On release the body keeps the speed of the flick and a
 * critically damped spring brings it back to face front, like the character screens of an action game. Under Reduced
 * motion nothing moves by itself: no breathing, no inertia and no spring; the body stays where it was left until a
 * double click (or {@link #reset}) turns it front, and the head still follows the pointer because that is the user's own
 * movement.
 */
public final class ModelPose {
	/** Degrees of spin per GUI unit of drag. */
	public static final double DEG_PER_PX = 2.2;
	private static final double SPRING_K = 42, SPRING_C = 2 * Math.sqrt(SPRING_K);
	private static final double MAX_FLICK = 900;

	private double spin, vel, head, tilt, breathYaw, breathPitch;
	private boolean dragging;
	private double flickSmooth;

	public void press() { dragging = true; vel = 0; flickSmooth = 0; }

	/** The pointer moved {@code dxPx} while held, {@code dtSec} since the last move. */
	public void dragBy(double dxPx, double dtSec) {
		if (!dragging) return;
		double d = dxPx * DEG_PER_PX;
		spin += d;
		if (dtSec > 1e-4) flickSmooth = 0.6 * flickSmooth + 0.4 * (d / dtSec);
	}

	public void release(boolean reduced) {
		if (!dragging) return;
		dragging = false;
		vel = reduced ? 0 : Math.clamp(flickSmooth, -MAX_FLICK, MAX_FLICK);
	}

	/** Back to facing front (animated by the spring, or at once with Reduced motion). */
	public void reset(boolean reduced) {
		dragging = false;
		vel = 0;
		if (reduced) spin = 0;
	}

	public boolean dragging() { return dragging; }

	/**
	 * Advances {@code dtSec}. {@code lookX}/{@code lookY} are the pointer's direction from the portal in -1..1 (right,
	 * down). {@code timeSec} drives the breathing.
	 */
	public void step(double dtSec, double timeSec, double lookX, double lookY, boolean reduced) {
		double dt = Math.clamp(dtSec, 0, 0.05);
		if (!dragging && !reduced) {
			double target = Math.round(spin / 360) * 360.0;
			double acc = -SPRING_K * (spin - target) - SPRING_C * vel;
			vel += acc * dt;
			spin += vel * dt;
			if (Math.abs(vel) < 0.4 && Math.abs(spin - target) < 0.15) { spin = 0; vel = 0; }
		}
		// the head follows the pointer, but only while the body faces the front
		double front = Math.max(0, Math.cos(Math.toRadians(spin)));
		double hk = reduced ? 1 : 1 - Math.exp(-9 * dt);
		head += (Math.clamp(lookX, -1, 1) * 24 * front - head) * hk;
		tilt += (Math.clamp(lookY, -1, 1) * 8 * front - tilt) * hk;
		if (reduced) { breathYaw = 0; breathPitch = 0; }
		else {
			double calm = dragging ? 0 : 1;
			breathYaw += (calm * 3.2 * Math.sin(timeSec * 2 * Math.PI / 5.2) - breathYaw) * (1 - Math.exp(-6 * dt));
			breathPitch += (calm * 1.1 * Math.sin(timeSec * 2 * Math.PI / 3.7 + 1.3) - breathPitch) * (1 - Math.exp(-6 * dt));
		}
	}

	/** Body yaw in degrees (positive turns the model to its left on screen). */
	public double bodyYaw() { return spin + breathYaw; }

	/** Head yaw relative to the body. */
	public double headYaw() { return head; }

	/** Head and camera pitch. */
	public double pitch() { return tilt + breathPitch; }

	/** True when the body is turned away from the front by more than a few degrees. */
	public boolean turned() { return Math.abs(spin) > 4; }
}
