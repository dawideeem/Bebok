import { readFile, writeFile } from 'node:fs/promises';

const packageJson = JSON.parse(await readFile(new URL('../package.json', import.meta.url)));
const output = new URL('../public/app-version.json', import.meta.url);

await writeFile(output, `${JSON.stringify({ version: packageJson.version }, null, 2)}\n`);
