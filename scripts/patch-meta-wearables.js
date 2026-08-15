const fs = require('fs');
const path = require('path');

const MOD_ROOT = path.join(__dirname, '..', 'node_modules', 'expo-meta-wearables');
const FILES_DIR = path.join(__dirname, 'meta-wearables-files');

const patches = [
  {
    src: path.join(FILES_DIR, 'build.gradle'),
    dest: path.join(MOD_ROOT, 'android', 'build.gradle'),
  },
  {
    src: path.join(FILES_DIR, 'ExpoMetaWearablesModule.kt'),
    dest: path.join(MOD_ROOT, 'android', 'src', 'main', 'java', 'expo', 'modules', 'metawearables', 'ExpoMetaWearablesModule.kt'),
  },
  {
    src: path.join(FILES_DIR, 'index.js'),
    dest: path.join(MOD_ROOT, 'build', 'index.js'),
  },
  {
    src: path.join(FILES_DIR, 'index.d.ts'),
    dest: path.join(MOD_ROOT, 'build', 'index.d.ts'),
  },
];

if (!fs.existsSync(MOD_ROOT)) {
  console.log('[patch-meta-wearables] expo-meta-wearables not installed, skipping.');
  process.exit(0);
}

let applied = 0;
for (const { src, dest } of patches) {
  if (!fs.existsSync(src)) {
    console.error(`[patch-meta-wearables] Source file missing: ${src}`);
    process.exit(1);
  }

  const destDir = path.dirname(dest);
  if (!fs.existsSync(destDir)) {
    fs.mkdirSync(destDir, { recursive: true });
  }

  fs.copyFileSync(src, dest);
  applied++;
}

console.log(`[patch-meta-wearables] expo-meta-wearables patched (${applied} files).`);
