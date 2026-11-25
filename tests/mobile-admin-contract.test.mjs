import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";

const rootDir = process.cwd();

test("OpenAPI 3.1 mobile contract file exists and defines all core mobile admin endpoints", () => {
  const specPath = path.join(rootDir, "docs", "openapi-mobile-admin-v1.yaml");
  assert.equal(fs.existsSync(specPath), true);
  const spec = fs.readFileSync(specPath, "utf8");
  assert.match(spec, /openapi:\s*3\.1\.0/);
  assert.ok(spec.includes("/api/v1/mobile/admin"), "Expected versioned base server URL");
  for (const route of [
    "/auth/login",
    "/auth/refresh",
    "/auth/logout",
    "/auth/session",
    "/overview",
    "/records",
    "/meetings",
    "/media/upload",
    "/audit",
    "/export",
  ]) {
    assert.ok(spec.includes(route), `Missing OpenAPI route: ${route}`);
  }
});

test("Existing production web admin routes and auth files remain unweakened", () => {
  const adminAuth = fs.readFileSync(path.join(rootDir, "src", "lib", "adminAuth.ts"), "utf8");
  assert.match(adminAuth, /ADMIN_EMAILS/);
  assert.match(adminAuth, /isSameOriginRequest/);
  assert.match(adminAuth, /desa_admin_access_token/);
});

test("Android source, resources, and build configs contain no service role keys and disable release cleartext", () => {
  const androidRoot = path.join(rootDir, "desa-android-admin");
  const files = [];
  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        if (entry.name === ".github") continue;
        walk(full);
      } else if (/\.(kt|kts|xml|pro)$/.test(entry.name)) {
        files.push(full);
      }
    }
  }
  walk(androidRoot);
  assert.ok(files.length > 25, "Expected complete multi-module Android source tree");

  for (const file of files) {
    const content = fs.readFileSync(file, "utf8");
    assert.equal(
      content.includes("SUPABASE_SERVICE_ROLE_KEY"),
      false,
      `Forbidden secret reference in ${file}`
    );
  }

  const releaseNetCfg = fs.readFileSync(
    path.join(androidRoot, "app/src/main/res/xml/network_security_config.xml"),
    "utf8"
  );
  assert.match(releaseNetCfg, /cleartextTrafficPermitted="false"/);
});

test("Mobile backend routes enforce bearer verification and avoid wildcard CORS", () => {
  const mobileApiRoot = path.join(rootDir, "src", "app", "api", "v1", "mobile", "admin");
  const routeFiles = [];
  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (entry.name === "route.ts") routeFiles.push(full);
    }
  }
  walk(mobileApiRoot);
  assert.equal(routeFiles.length, 14);

  for (const file of routeFiles) {
    const code = fs.readFileSync(file, "utf8");
    assert.equal(
      code.includes("Access-Control-Allow-Origin"),
      false,
      `Unexpected CORS header in ${file}`
    );
    if (!file.endsWith("login/route.ts") && !file.endsWith("refresh/route.ts")) {
      assert.match(code, /verifyMobileBearerSession/, `Missing bearer check in ${file}`);
    }
  }
});

test("CSV escaping, Nairobi effective meeting state, and image upload rules match contract", () => {
  const dtoCode = fs.readFileSync(path.join(rootDir, "src", "lib", "mobileDto.ts"), "utf8");
  assert.match(dtoCode, /Closed automatically/);
  assert.match(dtoCode, /Africa\/Nairobi/);
  assert.ok(dtoCode.includes("formulaSafe"), "Expected formula-safe CSV escaping helper");

  const uploadCode = fs.readFileSync(
    path.join(rootDir, "src", "app", "api", "v1", "mobile", "admin", "media", "upload", "route.ts"),
    "utf8"
  );
  assert.match(uploadCode, /4\.5 \* 1024 \* 1024/);
  assert.match(uploadCode, /hasValidSignature/);
});
