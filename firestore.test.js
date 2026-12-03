const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "sanjayparida214@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validProfile(uid, username, fullName) {
  const ts = pastDate();
  return {
    userId: uid,
    username,
    usernameLower: username,
    fullName,
    bio: "Creating moments on Vyro",
    privateAccount: false,
    followersCount: 0,
    followingCount: 0,
    postsCount: 0,
    accountStatus: "active",
    showActivityStatus: true,
    allowMessagesFrom: "everyone",
    allowCommentsFrom: "everyone",
    storyPrivacy: "public",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPost(authorId, authorUsername) {
  const ts = pastDate();
  return {
    authorId,
    authorUsername,
    authorName: "Alice Creator",
    caption: "Golden hour neon skyline #vyro #photography",
    hashtags: ["vyro", "photography"],
    mediaItems: [],
    mediaType: "text",
    accentKey: "violet_pulse",
    location: "Bengaluru",
    taggedUsernames: [],
    visibility: "public",
    status: "published",
    likesCount: 0,
    commentsCount: 0,
    savesCount: 0,
    sharesCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all Vyro collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("profiles").where("accountStatus", "==", "active").get());
  await assertFails(unauthDb.collection("posts").where("status", "==", "published").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("reels").where("status", "==", "published").get());
  await assertFails(unauthDb.collection("stories").where("status", "==", "active").get());
  await assertFails(unauthDb.collection("conversations").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("reports").where("reporterId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("savedPosts").get());
});

test("Profile & PII isolation: owner writes profile and private PII, others cannot read PII or ghost-update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  // Valid profile create
  await assertSucceeds(aliceDb.collection("profiles").doc(ALICE_UID).set(validProfile(ALICE_UID, "alice_vyro", "Alice Verma")));
  // Username reservation
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_vyro").set({
    userId: ALICE_UID,
    username: "alice_vyro",
    createdAt: ts,
  }));

  // Private PII doc (including verified phone number & linked providers)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
    userId: ALICE_UID,
    email: "alice@example.com",
    phoneNumber: "+919876543210",
    phoneVerified: true,
    linkedProviders: ["google.com", "phone"],
    ageVerified: true,
    birthYear: 1998,
    tosAccepted: true,
    notifyLikes: true,
    notifyComments: true,
    notifyFollows: true,
    notifyMessages: true,
    notifyAnnouncements: true,
    createdAt: ts,
    updatedAt: ts,
  }));

  // Owner can sync newly linked phone & provider info
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
    phoneNumber: "+919876543211",
    phoneVerified: true,
    linkedProviders: ["google.com", "phone"],
    updatedAt: pastDate(1000),
  }));

  // Bob can read Alice's public profile via filtered query, but NEVER private PII (email/phone)
  await assertSucceeds(bobDb.collection("profiles").where("accountStatus", "==", "active").get());
  await assertFails(bobDb.collection("profiles").get()); // unfiltered list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
    phoneVerified: false,
    updatedAt: pastDate(500),
  }));

  // Shadow update with ghost field & self-modification of accountStatus denied
  await assertFails(aliceDb.collection("profiles").doc(ALICE_UID).update({
    isVerified: true,
    updatedAt: pastDate(1000),
  }));
  await assertFails(aliceDb.collection("profiles").doc(ALICE_UID).update({
    accountStatus: "banned",
    updatedAt: pastDate(1000),
  }));

  // Valid owner edit succeeds
  await assertSucceeds(aliceDb.collection("profiles").doc(ALICE_UID).update({
    bio: "Updated Vyro bio",
    privateAccount: true,
    updatedAt: pastDate(1000),
  }));

  // Future timestamp rejected
  await assertFails(bobDb.collection("profiles").doc(BOB_UID).set({
    ...validProfile(BOB_UID, "bob_future", "Bob Future"),
    createdAt: new Date(Date.now() + 120000),
  }));
});

test("Posts, comments, likes: Kotlin-mirrored writes, edits, engagement counters, and filtered queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(aliceDb.collection("posts").doc("post_1").set(validPost(ALICE_UID, "alice_vyro")));

  // Reject extra @DocumentId 'id' field on create
  await assertFails(aliceDb.collection("posts").doc("post_2").set({
    id: "post_2",
    ...validPost(ALICE_UID, "alice_vyro"),
  }));

  // Filtered public feed query succeeds; unfiltered list fails
  await assertSucceeds(
    bobDb.collection("posts").where("status", "==", "published").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("posts").get());

  // Bob likes Alice's post and comments
  await assertSucceeds(bobDb.collection("posts").doc("post_1").collection("likes").doc(BOB_UID).set({
    userId: BOB_UID,
    targetId: "post_1",
    createdAt: ts,
  }));
  await assertSucceeds(bobDb.collection("posts").doc("post_1").update({
    likesCount: 1,
    updatedAt: pastDate(1000),
  }));
  await assertSucceeds(bobDb.collection("posts").doc("post_1").collection("comments").doc("c_1").set({
    postId: "post_1",
    authorId: BOB_UID,
    authorUsername: "bob_dev",
    authorName: "Bob Dev",
    text: "Awesome shot!",
    likesCount: 0,
    status: "active",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Bob cannot edit Alice's caption or delete Alice's post
  await assertFails(bobDb.collection("posts").doc("post_1").update({
    caption: "Hacked",
    updatedAt: pastDate(500),
  }));
  await assertFails(bobDb.collection("posts").doc("post_1").delete());

  // Alice can edit her own post caption
  await assertSucceeds(aliceDb.collection("posts").doc("post_1").update({
    caption: "Updated skyline caption #vyro",
    updatedAt: pastDate(500),
  }));
});

test("Reels and 24-hour Stories: creation, active queries, and story view/reaction permissions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(aliceDb.collection("reels").doc("reel_1").set({
    authorId: ALICE_UID,
    authorUsername: "alice_vyro",
    authorName: "Alice",
    caption: "Night drive vibes #reels",
    hashtags: ["reels"],
    audioTitle: "Original Audio - alice_vyro",
    accentKey: "electric_cyan",
    durationSec: 22,
    status: "published",
    likesCount: 0,
    commentsCount: 0,
    viewsCount: 0,
    savesCount: 0,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(bobDb.collection("reels").where("status", "==", "published").get());

  await assertSucceeds(aliceDb.collection("stories").doc("story_1").set({
    authorId: ALICE_UID,
    authorUsername: "alice_vyro",
    authorName: "Alice",
    storyType: "text",
    textContent: "Hello Vyro!",
    gradientKey: "aurora_magenta",
    musicLabel: "Midnight Synth",
    privacy: "public",
    status: "active",
    expiresAtMillis: Date.now() + 86400000,
    viewsCount: 0,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(bobDb.collection("stories").where("status", "==", "active").get());

  // Bob views and reacts to Alice's story
  await assertSucceeds(bobDb.collection("stories").doc("story_1").collection("views").doc(BOB_UID).set({
    storyId: "story_1",
    storyAuthorId: ALICE_UID,
    viewerId: BOB_UID,
    viewerUsername: "bob_dev",
    viewerName: "Bob",
    reaction: "🔥",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Alice (story owner) can list views; Charlie cannot
  await assertSucceeds(aliceDb.collection("stories").doc("story_1").collection("views").where("storyAuthorId", "==", ALICE_UID).get());
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("stories").doc("story_1").collection("views").where("storyAuthorId", "==", ALICE_UID).get());
});

test("Follow system: deduplicated follow IDs and private request acceptance", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  const followId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(aliceDb.collection("follows").doc(followId).set({
    followerId: ALICE_UID,
    followingId: BOB_UID,
    followerUsername: "alice_vyro",
    followerName: "Alice",
    followingUsername: "bob_dev",
    followingName: "Bob",
    status: "pending",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Self-follow rejected
  await assertFails(aliceDb.collection("follows").doc(`${ALICE_UID}_${ALICE_UID}`).set({
    followerId: ALICE_UID,
    followingId: ALICE_UID,
    followerUsername: "alice_vyro",
    followerName: "Alice",
    followingUsername: "alice_vyro",
    followingName: "Alice",
    status: "accepted",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Alice cannot self-accept her own pending follow request; Bob can accept
  await assertFails(aliceDb.collection("follows").doc(followId).update({ status: "accepted", updatedAt: pastDate(500) }));
  await assertSucceeds(bobDb.collection("follows").doc(followId).update({ status: "accepted", updatedAt: pastDate(500) }));
});

test("Direct Messages & Private Saved Posts: strict participant and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate();
  const convoId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(aliceDb.collection("conversations").doc(convoId).set({
    participantIds: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    participantUsernames: { [ALICE_UID]: "alice_vyro", [BOB_UID]: "bob_dev" },
    lastMessage: "Hey Bob!",
    lastSenderId: ALICE_UID,
    status: "active",
    mutedBy: [],
    createdAt: ts,
    updatedAt: ts,
  }));

  await assertSucceeds(aliceDb.collection("conversations").doc(convoId).collection("messages").doc("msg_1").set({
    conversationId: convoId,
    senderId: ALICE_UID,
    participantIds: [ALICE_UID, BOB_UID],
    text: "Hey Bob!",
    messageType: "text",
    readBy: [ALICE_UID],
    createdAt: ts,
  }));

  // Participants can query; Charlie is strictly denied
  await assertSucceeds(bobDb.collection("conversations").where("participantIds", "array-contains", BOB_UID).get());
  await assertSucceeds(bobDb.collection("conversations").doc(convoId).collection("messages").where("participantIds", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("conversations").doc(convoId).get());
  await assertFails(charlieDb.collection("conversations").doc(convoId).collection("messages").doc("msg_1").get());

  // Bob cannot delete Alice's message; Alice can
  await assertFails(bobDb.collection("conversations").doc(convoId).collection("messages").doc("msg_1").delete());
  await assertSucceeds(aliceDb.collection("conversations").doc(convoId).collection("messages").doc("msg_1").delete());

  // Saved posts & collections are owner-only
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savedPosts").doc("post_1").set({
    userId: ALICE_UID,
    postId: "post_1",
    collectionId: "all",
    postCaption: "Saved caption",
    postAuthorUsername: "bob_dev",
    createdAt: ts,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savedPosts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("savedPosts").get());
});

test("Safety Reports & Admin Authorization: spoofed email denied, verified admin allowed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const ts = pastDate();

  // Seed a profile to moderate
  await aliceDb.collection("profiles").doc(ALICE_UID).set(validProfile(ALICE_UID, "alice_vyro", "Alice"));

  // Alice files a report
  await assertSucceeds(aliceDb.collection("reports").doc("rep_1").set({
    reporterId: ALICE_UID,
    targetType: "post",
    targetId: "post_99",
    reason: "spam",
    details: "Repeated spam links",
    status: "open",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Non-admin & unverified-email spoof admin cannot resolve report, suspend user, or log admin actions
  await assertFails(aliceDb.collection("reports").doc("rep_1").update({ status: "resolved", updatedAt: pastDate(500) }));
  await assertFails(spoofAdminDb.collection("reports").doc("rep_1").update({ status: "resolved", updatedAt: pastDate(500) }));
  await assertFails(spoofAdminDb.collection("profiles").doc(ALICE_UID).update({ accountStatus: "suspended", updatedAt: pastDate(500) }));
  await assertFails(spoofAdminDb.collection("adminLogs").doc("log_1").set({
    adminId: "spoof_uid",
    action: "suspend_user",
    targetType: "user",
    targetId: ALICE_UID,
    createdAt: ts,
  }));

  // Verified admin succeeds
  await assertSucceeds(realAdminDb.collection("reports").doc("rep_1").update({ status: "resolved", updatedAt: pastDate(500) }));
  await assertSucceeds(realAdminDb.collection("profiles").doc(ALICE_UID).update({ accountStatus: "suspended", updatedAt: pastDate(500) }));
  await assertSucceeds(realAdminDb.collection("announcements").doc("ann_1").set({
    title: "Welcome to Vyro",
    body: "Community guidelines updated.",
    authorId: ADMIN_UID,
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(realAdminDb.collection("adminLogs").doc("log_1").set({
    adminId: ADMIN_UID,
    action: "suspend_user",
    targetType: "user",
    targetId: ALICE_UID,
    note: "Verified policy violation",
    createdAt: ts,
  }));
});
