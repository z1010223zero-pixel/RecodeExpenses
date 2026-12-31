// Run with Node 18+ before pushing to gh-pages. Pass --online to verify GitHub assets.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const read = name => readFileSync(new URL(name, import.meta.url), 'utf8');
const base = 'https://z1010223zero-pixel.github.io/RecodeExpenses/';
const pages = { 'zh-CN': '', en: 'en.html' };
const sitemap = read('sitemap.xml');
let apk;
for (const [language, path] of Object.entries(pages)) {
  const html = read(path || 'index.html');
  assert(html.includes('<html lang="' + language + '">'));
  assert(sitemap.includes('<loc>' + base + path + '</loc>'));
  assert(html.includes('rel="canonical" href="' + base + path + '"'));
  for (const [lang, route] of Object.entries(pages)) {
    assert(html.includes('hreflang="' + lang + '" href="' + base + route + '"'));
  }
  const app = JSON.parse(html.match(/application\/ld\+json">([\s\S]*?)<\/script>/)[1]);
  assert.equal(app.url, base + path);
  const image = html.match(/property="og:image" content="([^"]+)"/)[1];
  assert.equal(image, base + 'share-' + language.slice(0, 2) + '.jpg');
  assert(readFileSync(new URL(image.slice(base.length), import.meta.url)).length > 0);
  for (const [, file] of html.matchAll(/(?:src|data-shot|href)="([^"]+)"/g)) {
    if (file.startsWith('#')) assert(html.includes('id="' + file.slice(1) + '"'));
    else if (!file.startsWith('https:') && file !== './') read(file);
  }
  const url = html.match(/href="([^"]+-release\.apk)"/)[1];
  const prefix = url.slice(0, url.lastIndexOf('/') + 1);
  const tag = prefix.split('/').at(-2);
  assert.equal(url, prefix + 'RecordExpenses-' + tag + '-release.apk');
  assert(html.includes('href="' + prefix + 'SHA256SUMS.txt"'));
  assert.equal(url, apk ?? url);
  apk = url;
}
if (process.argv.includes('--online')) {
  const sums = await fetch(new URL('SHA256SUMS.txt', apk));
  assert(sums.ok);
  const filename = apk.split('/').pop();
  assert((await sums.text()).split('\n').some(line =>
    /^[a-f0-9]{64} /.test(line) && line.trim().split(/\s+/).pop() === filename));
  assert((await fetch(apk, {method: 'HEAD'})).ok);
}
console.log('Verified both pages:', apk);
