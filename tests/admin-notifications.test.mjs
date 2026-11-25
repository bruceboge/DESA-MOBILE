import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import ts from "typescript";

const rootDir = process.cwd();

function loadTypeScriptModule(relativePath) {
  const source = fs.readFileSync(path.join(rootDir, relativePath), "utf8");
  const transpiled = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022,
      esModuleInterop: true,
    },
  });
  const mod = { exports: {} };
  const fn = new vm.Script(transpiled.outputText, { filename: relativePath });
  fn.runInNewContext({
    module: mod,
    exports: mod.exports,
    require: () => ({}),
    Date,
    Set,
    Map,
    Array,
    Object,
    String,
    Number,
    Boolean,
    RegExp,
  });
  return mod.exports;
}

const classifier = loadTypeScriptModule("src/lib/adminNotificationTypes.ts");

test("classifies pending article submissions and ignores published or trashed articles", () => {
  const pending = classifier.classifyPortalRecordToNotification({
    id: "art-101",
    recordType: "article",
    data: {
      title: "Autonomous Microgrid Controller",
      author: "Jane Mwangi",
      department: "Electrical & Electronics Engineering",
      status: "Pending Review",
    },
    createdAt: "2026-11-24T10:00:00.000Z",
  });

  assert.ok(pending);
  assert.equal(pending.id, "article:art-101");
  assert.equal(pending.category, "article");
  assert.equal(pending.priority, "high");
  assert.equal(pending.targetTab, "blog");
  assert.match(pending.subtitle, /Autonomous Microgrid Controller/);
  assert.match(pending.subtitle, /Jane Mwangi/);

  assert.equal(
    classifier.classifyPortalRecordToNotification({
      id: "art-102",
      recordType: "article",
      data: { title: "Published", author: "A", status: "Published" },
    }),
    null
  );

  assert.equal(
    classifier.classifyPortalRecordToNotification({
      id: "art-103",
      recordType: "article",
      data: { title: "Pending", author: "A", status: "Pending Review" },
      trashedAt: "2026-11-24T11:00:00.000Z",
    }),
    null
  );
});

test("classifies pending gala registrations with distinct priority for M-Pesa verification vs unpaid", () => {
  const pendingVerify = classifier.classifyPortalRecordToNotification({
    id: "gala-201",
    recordType: "gala",
    data: {
      name: "Brian Kamau",
      attendeeType: "dekut_student",
      ticketPriceKsh: 1500,
      mpesaRef: "UJK892LM10",
      paymentStatus: "Pending verification",
      contact: "+254700000001",
    },
    createdAt: "2026-11-24T10:05:00.000Z",
  });

  assert.ok(pendingVerify);
  assert.equal(pendingVerify.category, "gala");
  assert.equal(pendingVerify.priority, "high");
  assert.equal(pendingVerify.targetTab, "records");
  assert.equal(pendingVerify.targetGroup, "gala");
  assert.match(pendingVerify.title, /awaiting verification/i);
  assert.match(pendingVerify.subtitle, /M-Pesa UJK892LM10/);
  assert.equal(pendingVerify.subtitle.includes("+254700000001"), false);

  const unpaid = classifier.classifyPortalRecordToNotification({
    id: "gala-202",
    recordType: "gala",
    data: {
      name: "Grace Wanjiku",
      attendeeType: "alumni",
      paymentStatus: "Unpaid",
    },
  });
  assert.ok(unpaid);
  assert.equal(unpaid.priority, "normal");

  assert.equal(
    classifier.classifyPortalRecordToNotification({
      id: "gala-203",
      recordType: "gala",
      data: { name: "Verified Guest", paymentStatus: "Verified" },
    }),
    null
  );
});

test("classifies urgent contact inquiries and filters out non-urgent or resolved inquiries", () => {
  const urgentSubject = classifier.classifyPortalRecordToNotification({
    id: "contact-301",
    recordType: "contact",
    data: {
      ticketId: "MSG-2026-000042",
      name: "Samuel Ochieng",
      email: "samuel@example.com",
      category: "Gala Inquiry",
      subject: "URGENT: M-Pesa payment failed twice",
      message: "My payment was deducted but ticket confirmation failed.",
      status: "New / Unread",
    },
    createdAt: "2026-11-24T10:10:00.000Z",
  });

  assert.ok(urgentSubject);
  assert.equal(urgentSubject.category, "contact");
  assert.equal(urgentSubject.priority, "urgent");
  assert.equal(urgentSubject.targetTab, "records");
  assert.equal(urgentSubject.targetGroup, "contacts");
  assert.match(urgentSubject.subtitle, /MSG-2026-000042/);
  assert.equal(urgentSubject.subtitle.includes("samuel@example.com"), false);

  const routine = classifier.classifyPortalRecordToNotification({
    id: "contact-302",
    recordType: "contact",
    data: {
      name: "Student",
      category: "General Inquiry",
      subject: "Question about next semester mentorship",
      message: "Hello team, when will the next engineering seminar calendar be released?",
      status: "New / Unread",
    },
  });
  assert.equal(routine, null);

  const resolvedUrgent = classifier.classifyPortalRecordToNotification({
    id: "contact-303",
    recordType: "contact",
    data: {
      name: "Student",
      category: "Complaint",
      subject: "Urgent incident follow-up",
      message: "Please assist ASAP.",
      status: "Resolved",
    },
  });
  assert.equal(resolvedUrgent, null);
});

test("sorts unread urgent notifications before high, normal, and read items", () => {
  const items = [
    {
      id: "gala:1",
      recordId: "1",
      recordType: "gala",
      category: "gala",
      priority: "normal",
      title: "Unpaid gala",
      subtitle: "A",
      status: "Unpaid",
      createdAt: "2026-11-24T12:00:00.000Z",
      read: false,
      targetTab: "records",
      targetGroup: "gala",
    },
    {
      id: "contact:2",
      recordId: "2",
      recordType: "contact",
      category: "contact",
      priority: "urgent",
      title: "Urgent inquiry",
      subtitle: "B",
      status: "New / Unread",
      createdAt: "2026-11-24T11:00:00.000Z",
      read: true,
      targetTab: "records",
      targetGroup: "contacts",
    },
    {
      id: "article:3",
      recordId: "3",
      recordType: "article",
      category: "article",
      priority: "high",
      title: "Article",
      subtitle: "C",
      status: "Pending Review",
      createdAt: "2026-11-24T09:00:00.000Z",
      read: false,
      targetTab: "blog",
    },
    {
      id: "contact:4",
      recordId: "4",
      recordType: "contact",
      category: "contact",
      priority: "urgent",
      title: "Live Urgent",
      subtitle: "D",
      status: "New / Unread",
      createdAt: "2026-11-24T08:00:00.000Z",
      read: false,
      targetTab: "records",
      targetGroup: "contacts",
    },
  ];

  const sorted = classifier.sortAdminNotifications(items);
  assert.deepEqual(
    Array.from(sorted.map((item) => item.id)),
    ["contact:4", "article:3", "gala:1", "contact:2"]
  );
  const summary = classifier.summarizeNotifications(sorted);
  assert.equal(summary.unreadCount, 3);
  assert.equal(summary.urgentCount, 1);
});

test("notification API routes enforce admin session auth, same-origin CSRF, and audit logging", () => {
  const restRoute = fs.readFileSync(
    path.join(rootDir, "src", "app", "api", "admin", "notifications", "route.ts"),
    "utf8"
  );
  const streamRoute = fs.readFileSync(
    path.join(rootDir, "src", "app", "api", "admin", "notifications", "stream", "route.ts"),
    "utf8"
  );
  const dataStore = fs.readFileSync(path.join(rootDir, "src", "lib", "dataStore.ts"), "utf8");
  const uiComponent = fs.readFileSync(
    path.join(rootDir, "src", "components", "admin", "AdminNotificationCenter.tsx"),
    "utf8"
  );

  assert.match(restRoute, /isAdminSessionValid/);
  assert.match(restRoute, /isSameOriginRequest/);
  assert.match(restRoute, /recordAdminAction/);
  assert.match(restRoute, /Cache-Control.*no-store/);

  assert.match(streamRoute, /isAdminSessionValid/);
  assert.match(streamRoute, /text\/event-stream/);
  assert.match(streamRoute, /notifications:init/);
  assert.match(streamRoute, /notification:upsert/);
  assert.match(streamRoute, /notification:resolved/);
  assert.match(streamRoute, /notifications:read_state/);

  assert.match(dataStore, /publishNotificationForRecord/);
  assert.equal(uiComponent.includes("dangerouslySetInnerHTML"), false);
  assert.match(uiComponent, /new EventSource\("\/api\/admin\/notifications\/stream"/);
});
