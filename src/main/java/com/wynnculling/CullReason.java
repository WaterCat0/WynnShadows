package com.wynnculling;

/**
 * Why the shadow gate reached its verdict.
 *
 * <p>The gate used to answer yes or no, which was fine until debug mode needed to say what a
 * setting actually caught. Returning the reason keeps the decision and the explanation in one
 * place, so the log cannot drift from the real behaviour.
 */
public enum CullReason {

	SELF(false, "you"),
	MOUNT(false, "you are riding it"),
	KEEP(false, "kept"),
	KEEP_REAL_PLAYER(false, "real player"),
	NO_PASS(false, "not a shadow pass"),

	CULL_ALL(true, "everything-but-you mode"),
	ENTITY_CULLING(true, "EntityCulling verdict"),
	KEEP_PLAYERS(true, "not a real player"),
	MODEL_RANGE(true, "past model range"),
	DECOR_RANGE(true, "past decor range"),
	IDENTITY(true, "identity rule"),
	NPC_TAG(true, "under an NPC nameplate");

	private final boolean culls;
	private final String label;

	CullReason(boolean culls, String label) {
		this.culls = culls;
		this.label = label;
	}

	/** True when the entity should be skipped in this pass. */
	public boolean culls() {
		return culls;
	}

	/** Short text for the debug log. */
	public String label() {
		return label;
	}
}
