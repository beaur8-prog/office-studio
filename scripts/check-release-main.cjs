'use strict';

const { execFileSync } = require('node:child_process');
const { readFileSync } = require('node:fs');
const path = require('node:path');

function requireReleaseMain(cwd, { tag } = {}) {
  const git = (...args) => execFileSync('git', args, { cwd, encoding: 'utf8' }).trim();
  const branch = git('branch', '--show-current');
  if (branch !== 'main' || (process.env.GITHUB_REF && process.env.GITHUB_REF !== 'refs/heads/main')) {
    throw new Error('Release work must run from the main branch.');
  }
  if (git('status', '--porcelain', '--untracked-files=no')) {
    throw new Error('Commit tracked changes before preparing a release.');
  }
  const commit = git('rev-parse', 'HEAD');
  const remote = git('ls-remote', '--exit-code', 'origin', 'refs/heads/main').split(/\s+/)[0];
  if (commit !== remote) throw new Error('Release source must match the current origin/main commit.');
  if (tag) {
    if (!/^(?:v|mac-v|android-v)\d+\.\d+\.\d+$/.test(tag)) throw new Error('Invalid release tag.');
    const source = git('rev-parse', '--verify', `refs/tags/${tag}^{commit}`);
    try { git('merge-base', '--is-ancestor', source, commit); }
    catch { throw new Error('The release tag is not included in main. Merge its source first.'); }
  }
  return commit;
}

function requireSuiteSources(cwd, target) {
  const locks = { win: 'suite-lock.json', mac: 'mac/suite-lock.json' };
  if (!Object.hasOwn(locks, target)) throw new Error('Expected a Windows or Mac suite target.');
  const { apps } = JSON.parse(readFileSync(path.join(cwd, locks[target]), 'utf8'));
  const github = (endpoint, expression) =>
    execFileSync('gh', ['api', endpoint, '--jq', expression], { encoding: 'utf8' }).trim();
  for (const id of ['sheet', 'slide', 'word']) {
    const app = apps.find(entry => entry.id === id);
    if (!/^[a-f0-9]{40}$/.test(app?.sourceCommit ?? '') || !/^\d+\.\d+\.\d+$/.test(app?.version ?? '')) {
      throw new Error('Missing release source or version for ' + id);
    }
    const repository = 'repos/beaur8-prog/' + id + '-studio';
    const tag = 'v' + app.version;
    if (github(repository + '/commits/' + tag, '.sha') !== app.sourceCommit) {
      throw new Error(id + ': ' + tag + ' does not match the locked source commit.');
    }
    if (github(repository + '/compare/' + app.sourceCommit + '...main', '.merge_base_commit.sha') !== app.sourceCommit) {
      throw new Error(id + ': the locked source commit is outside GitHub main.');
    }
  }
}

module.exports = { requireReleaseMain, requireSuiteSources };

if (require.main === module) {
  try {
    const cwd = process.cwd();
    const [argument, target] = process.argv.slice(2);
    if (argument === '--target' && !target) throw new Error('Expected --target win or --target mac.');
    const commit = requireReleaseMain(cwd, { tag: argument === '--target' ? undefined : argument });
    if (target) requireSuiteSources(cwd, target);
    console.log(commit);
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
