const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_raxxon_01";
const DELEGATED_ADMIN_UID = "admin_sekretaris_02";
const USER_ALICE = "user_alice_01";
const USER_BOB = "user_bob_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60_000) {
  return new Date(Date.now() + msAhead);
}

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "raxx3004@gmail.com",
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: "raxx3004@gmail.com",
    email_verified: false,
  });
}

function aliceContext() {
  return testEnv.authenticatedContext(USER_ALICE, {
    email: "alice@example.com",
    email_verified: true,
  });
}

function bobContext() {
  return testEnv.authenticatedContext(USER_BOB, {
    email: "bob@example.com",
    email_verified: true,
  });
}

function validBookmarkPayload(overrides = {}) {
  return {
    usfmBook: "JHN",
    chapter: 3,
    verseNumber: 16,
    reference: "Yohanes 3:16",
    text: "Karena begitu besar kasih Allah akan dunia ini...",
    translationCode: "BM",
    savedAtMillis: Date.now() - 1000,
    updatedAt: pastDate(1000),
    ...overrides,
  };
}

function validHighlightPayload(overrides = {}) {
  return {
    usfmBook: "PSA",
    chapter: 23,
    verseNumber: 1,
    reference: "Mazmur 23:1",
    text: "TUHAN adalah gembalaku, takkan kekurangan aku.",
    translationCode: "TB",
    colorCode: "YELLOW",
    updatedAtMillis: Date.now() - 1000,
    updatedAt: pastDate(1000),
    ...overrides,
  };
}

function validNotePayload(overrides = {}) {
  return {
    usfmBook: "JHN",
    chapter: 3,
    verseNumber: 16,
    reference: "Yohanes 3:16",
    text: "Karena begitu besar kasih Allah akan dunia ini...",
    translationCode: "BM",
    noteText: "Ayat kunci tentang kasih karunia Allah.",
    updatedAtMillis: Date.now() - 1000,
    updatedAt: pastDate(1000),
    ...overrides,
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

// 1. Pruned collections must be fully denied even for bootstrapped admin
test("Pruned legacy collections (news, schedules, gallery, info, categories, presets, checklists, liked_photos) are denied", async () => {
  const adminDb = adminContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(5000);

  const prunedCollections = [
    "news",
    "schedules",
    "gallery_photos",
    "info_sections",
    "news_categories",
    "schedule_categories",
    "gallery_categories",
    "info_categories",
    "news_cover_presets",
    "info_checklists",
    "church_members",
    "church_member_details",
  ];

  for (const col of prunedCollections) {
    await assertFails(adminDb.collection(col).doc("doc1").set({ title: "Legacy", createdAt: ts }));
    await assertFails(adminDb.collection(col).doc("doc1").get());
    await assertFails(unauthDb.collection(col).doc("doc1").get());
  }

  await assertFails(
    aliceContext().firestore().collection("users").doc(USER_ALICE).collection("liked_photos").doc("photo1").set({
      photoId: "photo1",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceContext().firestore().collection("users").doc(USER_ALICE).collection("fcm_tokens").doc("tok1").set({
      token: "abcdefghijklmnop",
      newsEnabled: true,
      schedulesEnabled: true,
      updatedAt: ts,
    })
  );
});

// 2. Bible bookmarks: owner CRUD, list, cross-user & unauth denial, schema validation
test("Bible bookmarks enforce owner isolation and strict field validation", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const docRef = aliceDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").doc("BM__JHN__3__16");

  // Unauthenticated denied
  await assertFails(unauthDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").doc("BM__JHN__3__16").set(validBookmarkPayload()));
  await assertFails(unauthDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").get());

  // Owner create, read, update, list
  await assertSucceeds(docRef.set(validBookmarkPayload()));
  await assertSucceeds(docRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").get());
  await assertSucceeds(docRef.set(validBookmarkPayload({ text: "Updated verse text.", savedAtMillis: Date.now() - 500 })));

  // Cross-user read/list/write/delete denied
  const bobRef = bobDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").doc("BM__JHN__3__16");
  await assertFails(bobRef.get());
  await assertFails(bobDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").get());
  await assertFails(bobRef.set(validBookmarkPayload()));
  await assertFails(bobRef.delete());

  // Invalid payloads denied
  await assertFails(docRef.set(validBookmarkPayload({ id: "should_not_exist" })));
  await assertFails(docRef.set(validBookmarkPayload({ usfmBook: "jhn" }))); // lowercase
  await assertFails(docRef.set(validBookmarkPayload({ chapter: 0 })));
  await assertFails(docRef.set(validBookmarkPayload({ chapter: 201 })));
  await assertFails(docRef.set(validBookmarkPayload({ verseNumber: 0 })));
  await assertFails(docRef.set(validBookmarkPayload({ text: "" })));
  await assertFails(docRef.set(validBookmarkPayload({ text: "x".repeat(4001) })));
  await assertFails(docRef.set(validBookmarkPayload({ reference: "r".repeat(121) })));
  await assertFails(docRef.set(validBookmarkPayload({ translationCode: "bad-code" })));
  await assertFails(docRef.set(validBookmarkPayload({ savedAtMillis: -1 })));
  await assertFails(docRef.set(validBookmarkPayload({ updatedAt: futureDate() })));

  // Invalid doc id containing pipe denied
  await assertFails(
    aliceDb.collection("users").doc(USER_ALICE).collection("bible_bookmarks").doc("BM|JHN|3|16").set(validBookmarkPayload())
  );

  // Owner delete allowed
  await assertSucceeds(docRef.delete());
});

// 3. Bible highlights: owner CRUD, list, cross-user & unauth denial, color & field validation
test("Bible highlights enforce owner isolation, valid colors, and strict field validation", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const col = aliceDb.collection("users").doc(USER_ALICE).collection("bible_highlights");
  const docRef = col.doc("TB__PSA__23__1");

  // Unauthenticated denied
  await assertFails(unauthDb.collection("users").doc(USER_ALICE).collection("bible_highlights").doc("TB__PSA__23__1").set(validHighlightPayload()));

  // Owner create/update/get/list for all allowed colors and hex codes
  for (const colorCode of ["YELLOW", "GREEN", "BLUE", "PINK", "ORANGE", "PURPLE", "#FFD54F", "#3B82F6", "#10B981"]) {
    await assertSucceeds(docRef.set(validHighlightPayload({ colorCode })));
  }
  await assertSucceeds(docRef.get());
  await assertSucceeds(col.get());

  // Cross-user denied
  const bobRef = bobDb.collection("users").doc(USER_ALICE).collection("bible_highlights").doc("TB__PSA__23__1");
  await assertFails(bobRef.get());
  await assertFails(bobDb.collection("users").doc(USER_ALICE).collection("bible_highlights").get());
  await assertFails(bobRef.set(validHighlightPayload()));
  await assertFails(bobRef.delete());

  // Invalid payloads denied
  await assertFails(docRef.set(validHighlightPayload({ colorCode: "RED" })));
  await assertFails(docRef.set(validHighlightPayload({ colorCode: "yellow" })));
  await assertFails(docRef.set(validHighlightPayload({ colorCode: "#abcdef" })));
  await assertFails(docRef.set(validHighlightPayload({ colorCode: "#12345" })));
  await assertFails(docRef.set(validHighlightPayload({ colorCode: "#ZZZZZZ" })));
  await assertFails(docRef.set(validHighlightPayload({ id: "forbidden" })));
  await assertFails(docRef.set(validHighlightPayload({ text: "" })));
  await assertFails(docRef.set(validHighlightPayload({ text: "a".repeat(4001) })));
  await assertFails(docRef.set(validHighlightPayload({ updatedAt: futureDate() })));

  // Owner delete allowed
  await assertSucceeds(docRef.delete());
});

// 3b. Bible notes: owner CRUD, list, cross-user & unauth denial, field validation
test("Bible notes enforce owner isolation and strict field validation", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const col = aliceDb.collection("users").doc(USER_ALICE).collection("bible_notes");
  const docRef = col.doc("BM__JHN__3__16");

  // Unauthenticated denied
  await assertFails(unauthDb.collection("users").doc(USER_ALICE).collection("bible_notes").doc("BM__JHN__3__16").set(validNotePayload()));
  await assertFails(unauthDb.collection("users").doc(USER_ALICE).collection("bible_notes").get());

  // Owner create, read, update, list
  await assertSucceeds(docRef.set(validNotePayload()));
  await assertSucceeds(docRef.get());
  await assertSucceeds(col.get());
  await assertSucceeds(docRef.set(validNotePayload({ noteText: "Catatan dikemas kini.", updatedAtMillis: Date.now() - 500 })));

  // Cross-user read/list/write/delete denied
  const bobRef = bobDb.collection("users").doc(USER_ALICE).collection("bible_notes").doc("BM__JHN__3__16");
  await assertFails(bobRef.get());
  await assertFails(bobDb.collection("users").doc(USER_ALICE).collection("bible_notes").get());
  await assertFails(bobRef.set(validNotePayload()));
  await assertFails(bobRef.delete());

  // Invalid payloads denied
  await assertFails(docRef.set(validNotePayload({ id: "forbidden" })));
  await assertFails(docRef.set(validNotePayload({ noteText: "" })));
  await assertFails(docRef.set(validNotePayload({ noteText: "n".repeat(4001) })));
  await assertFails(docRef.set(validNotePayload({ text: "" })));
  await assertFails(docRef.set(validNotePayload({ text: "t".repeat(4001) })));
  await assertFails(docRef.set(validNotePayload({ usfmBook: "jhn" })));
  await assertFails(docRef.set(validNotePayload({ updatedAtMillis: -1 })));
  await assertFails(docRef.set(validNotePayload({ updatedAt: futureDate() })));

  // Invalid doc id containing pipe denied
  await assertFails(col.doc("BM|JHN|3|16").set(validNotePayload()));

  // Owner delete allowed
  await assertSucceeds(docRef.delete());
});

// 4. User profiles & bookmarks (DISCUSSION only) + Admin active users list
test("User profiles, admin active-users listing, and DISCUSSION-only bookmarks work properly", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const adminDb = adminContext().firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(USER_ALICE).set({
      displayName: "Alice",
      email: "alice@example.com",
      fellowshipGroup: "UMUM",
      createdAt: ts,
      updatedAt: ts,
      lastLoginAt: ts,
    })
  );

  // Non-admin cannot read Bob or list all users
  await assertFails(bobDb.collection("users").doc(USER_ALICE).get());
  await assertFails(aliceDb.collection("users").get());

  // Bootstrapped admin can list users (for Active Users Check)
  await assertSucceeds(adminDb.collection("users").get());

  // Spoofed unverified admin cannot list users
  await assertFails(spoofedAdminContext().firestore().collection("users").get());

  // Bookmarks allow DISCUSSION only
  const bmCol = aliceDb.collection("users").doc(USER_ALICE).collection("bookmarks");
  await assertSucceeds(
    bmCol.doc("discussion_post1").set({
      itemId: "post1",
      itemType: "DISCUSSION",
      title: "Diskusi Iman",
      createdAt: ts,
    })
  );
  await assertFails(
    bmCol.doc("news_n1").set({
      itemId: "n1",
      itemType: "NEWS",
      title: "Old News",
      createdAt: ts,
    })
  );
  await assertFails(
    bmCol.doc("schedule_s1").set({
      itemId: "s1",
      itemType: "SCHEDULE",
      title: "Old Schedule",
      createdAt: ts,
    })
  );
});

// 5. Admins delegation rules
test("Bootstrapped admin manages delegated admins; unverified spoof and non-admin denied", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const ts = pastDate(4000);

  await assertSucceeds(
    adminDb.collection("admins").doc(DELEGATED_ADMIN_UID).set({
      displayName: "Sekretaris",
      roleTitle: "Admin",
      addedBy: ADMIN_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(adminDb.collection("admins").get());

  await assertFails(
    spoofedAdminContext().firestore().collection("admins").doc("hack").set({
      displayName: "Hack",
      roleTitle: "Admin",
      addedBy: "spoof_uid",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("admins").doc("hack").set({
      displayName: "Hack",
      roleTitle: "Admin",
      addedBy: USER_ALICE,
      createdAt: ts,
    })
  );
});

// 6. Discussions, replies, atomic likes, file_chunks, and notification_events
test("Discussions, replies, atomic likes, and pruned notification_events enforce security rules", async () => {
  const aliceDb = aliceContext().firestore();
  const bobDb = bobContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(5000);

  const postRef = aliceDb.collection("discussions").doc("disc_1");
  await assertSucceeds(
    postRef.set({
      title: "Sharing Ayat Minggu Ini",
      content: "Bagaimana pandangan rekan-rekan tentang Yohanes 3:16?",
      authorId: USER_ALICE,
      authorName: "Alice",
      edited: false,
      published: true,
      likesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Guest can read published discussion
  await assertSucceeds(unauthDb.collection("discussions").doc("disc_1").get());

  // Atomic notification_event for DISCUSSION allowed
  await assertSucceeds(
    aliceDb.collection("notification_events").doc("evt_disc_1").set({
      title: "Perbincangan Baru",
      body: "Sharing Ayat Minggu Ini",
      eventType: "DISCUSSION",
      targetId: "disc_1",
      topic: "sib_toburon_discussions",
      published: true,
      authorId: USER_ALICE,
      createdAt: ts,
    })
  );

  // Pruned notification event types denied
  for (const oldType of ["NEWS", "SCHEDULE", "GALLERY", "INFO", "MEMBER_REGISTERED"]) {
    await assertFails(
      adminContext().firestore().collection("notification_events").doc(`evt_${oldType}`).set({
        title: "Old Notification",
        body: "Should fail",
        eventType: oldType,
        targetId: "item_1",
        topic: oldType === "MEMBER_REGISTERED" ? "sib_toburon_admin_members" : "sib_toburon_news",
        published: oldType !== "MEMBER_REGISTERED",
        authorId: ADMIN_UID,
        createdAt: ts,
      })
    );
  }

  // Atomic like by Bob succeeds; non-atomic increment fails
  await assertFails(
    bobDb.collection("discussions").doc("disc_1").update({
      likesCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  const likeBatch = bobDb.batch();
  likeBatch.set(bobDb.collection("users").doc(USER_BOB).collection("liked_discussions").doc("disc_1"), {
    discussionId: "disc_1",
    createdAt: pastDate(1000),
  });
  likeBatch.update(bobDb.collection("discussions").doc("disc_1"), {
    likesCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(likeBatch.commit());

  // Reply create & read
  await assertSucceeds(
    bobDb.collection("discussions").doc("disc_1").collection("replies").doc("rep_1").set({
      discussionId: "disc_1",
      authorId: USER_BOB,
      authorName: "Bob",
      text: "Sangat memberkati!",
      edited: false,
      likesCount: 0,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(unauthDb.collection("discussions").doc("disc_1").collection("replies").doc("rep_1").get());
});

// 7. app_config allows version only and denies pruned configs
test("app_config allows version reads and admin writes while denying pruned configs", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(4000);

  await assertSucceeds(
    adminDb.collection("app_config").doc("version").set({
      latestVersionCode: 10,
      latestVersionName: "1.1.0",
      releaseNotes: "Sync & Cross icon update",
      updateUrl: "https://example.com/app.apk",
      forceUpdate: false,
      updatedBy: ADMIN_UID,
      updatedAt: ts,
    })
  );
  await assertSucceeds(unauthDb.collection("app_config").doc("version").get());
  await assertFails(aliceDb.collection("app_config").doc("version").update({ latestVersionCode: 99 }));

  // /app_config/web public get, admin valid HTTPS write, non-admin & HTTP denied
  await assertSucceeds(
    adminDb.collection("app_config").doc("web").set({
      webAppUrl: "https://alkitab-raxx.web.app",
      updatedBy: ADMIN_UID,
      updatedAt: ts,
    })
  );
  await assertSucceeds(unauthDb.collection("app_config").doc("web").get());
  await assertSucceeds(aliceDb.collection("app_config").doc("web").get());
  await assertFails(
    aliceDb.collection("app_config").doc("web").set({
      webAppUrl: "https://evil.example.com",
      updatedBy: USER_ALICE,
      updatedAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("web").set({
      webAppUrl: "http://insecure.example.com",
      updatedBy: ADMIN_UID,
      updatedAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("web").set({
      webAppUrl: "https://alkitab-raxx.web.app",
      updatedBy: ADMIN_UID,
      extraField: true,
      updatedAt: ts,
    })
  );

  await assertFails(adminDb.collection("app_config").doc("member_registration").get());
  await assertFails(adminDb.collection("app_config").doc("main_theme").get());
  await assertFails(unauthDb.collection("app_config").doc("main_theme").get());
  await assertFails(
    adminDb.collection("app_config").doc("main_theme").set({
      christmasMode: true,
      updatedBy: ADMIN_UID,
      updatedAt: ts,
    })
  );
});

// 8. Custom Bible translations catalog (/bible_translations/{translationId})
test("Custom Bible translations allow public reads, admin writes, and enforce strict schema validation", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = aliceContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const ts = pastDate(3000);

  const validTranslation = (overrides = {}) => ({
    code: "KJV",
    displayName: "King James Version",
    languageLabel: "English",
    fileFormat: "USFM",
    fileName: "kjv.usfm",
    fileSizeBytes: 4200000,
    driveFileId: "1AbCdEfGhIjKlMnOpQrStUvWxYz",
    downloadUrl: "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz",
    bookCount: 66,
    chapterCount: 1189,
    uploadedBy: ADMIN_UID,
    uploaderName: "Admin",
    updatedAt: ts,
    ...overrides,
  });

  // Admin create succeeds for all 7 formats (including .usfm.zip / _usfm.zip / .sfm.zip / .usfx.zip / .xml)
  const validFormatSamples = [
    ["USFM", "kjv.usfm.zip", "USFMZ1"],
    ["USFM", "eng-kjv_usfm.zip", "USFMZ2"],
    ["USFM", "kjv.usfm", "TUSFM"],
    ["SFM", "tb.sfm.zip", "SFMZ1"],
    ["SFM", "tb.sfm", "TSFM"],
    ["PDB", "alkitab.pdb", "TPDB"],
    ["EPUB", "bible.epub", "TEPUB"],
    ["PDF", "bible.pdf", "TPDF"],
    ["USFX", "web.usfx.zip", "USFXZ1"],
    ["USFX", "web.usfx", "TUSFX"],
    ["USFX", "web.xml", "USFXML"],
    ["YES", "tb_id.yes", "TYES"],
  ];
  for (const [fmt, fileName, code] of validFormatSamples) {
    await assertSucceeds(
      adminDb.collection("bible_translations").doc(code).set(
        validTranslation({
          code,
          fileFormat: fmt,
          fileName,
        })
      )
    );
  }

  // Cross-format filename mismatches denied
  await assertFails(adminDb.collection("bible_translations").doc("BAD1").set(validTranslation({ code: "BAD1", fileFormat: "USFM", fileName: "bible.pdf" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD2").set(validTranslation({ code: "BAD2", fileFormat: "USFM", fileName: "bible.sfm.zip" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD3").set(validTranslation({ code: "BAD3", fileFormat: "USFM", fileName: "bible.usfx.zip" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD4").set(validTranslation({ code: "BAD4", fileFormat: "SFM", fileName: "bible.usfm.zip" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD5").set(validTranslation({ code: "BAD5", fileFormat: "PDF", fileName: "bible.usfm.zip" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD6").set(validTranslation({ code: "BAD6", fileFormat: "EPUB", fileName: "bible.zip" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD7").set(validTranslation({ code: "BAD7", fileFormat: "YES", fileName: "bible.pdb" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD8").set(validTranslation({ code: "BAD8", fileFormat: "PDB", fileName: "bible.epub" })));
  await assertFails(adminDb.collection("bible_translations").doc("BAD9").set(validTranslation({ code: "BAD9", fileFormat: "USFM", fileName: "bible.docx" })));

  // Public get and list succeed (guests & signed-in users)
  await assertSucceeds(unauthDb.collection("bible_translations").doc("USFMZ1").get());
  await assertSucceeds(unauthDb.collection("bible_translations").get());
  await assertSucceeds(aliceDb.collection("bible_translations").doc("TUSFM").get());

  // Non-admin, spoofed admin, and unauth writes/deletes denied
  await assertFails(aliceDb.collection("bible_translations").doc("KJV").set(validTranslation({ uploadedBy: USER_ALICE })));
  await assertFails(aliceDb.collection("bible_translations").doc("TUSFM").delete());
  await assertFails(unauthDb.collection("bible_translations").doc("KJV").set(validTranslation()));
  await assertFails(spoofDb.collection("bible_translations").doc("KJV").set(validTranslation({ uploadedBy: "spoof_uid" })));

  // Invalid payloads denied
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ id: "forbidden" })));
  await assertFails(adminDb.collection("bible_translations").doc("kjv").set(validTranslation({ code: "kjv" })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ code: "OTHER" })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ fileFormat: "DOCX" })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ downloadUrl: "https://evil.example.com/bible.usfm" })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ bookCount: 0 })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ chapterCount: 5001 })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ uploadedBy: USER_ALICE })));
  await assertFails(adminDb.collection("bible_translations").doc("KJV").set(validTranslation({ updatedAt: futureDate() })));

  // Admin delete succeeds
  await assertSucceeds(adminDb.collection("bible_translations").doc("TUSFM").delete());
});

