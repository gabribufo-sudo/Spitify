const fs = require('fs');
let html = fs.readFileSync('website/index.html', 'utf-8');

// Remove Verificato SHA-256 badges
html = html.replace(/<span class="badge badge-verified">[\s\S]*?<\/span>\s*<\/span>/g, '');
html = html.replace(/<span class="badge badge-verified">[\s\S]*?<\/span>/g, '');

// Clean up macos instruction for Gatekeeper
html = html.replace(/e supera\s*Gatekeeper con <code>xattr -cr \/Applications\/Spitify\.app<\/code> nel Terminale\./g, '');
html = html.replace(/, trascina in Applicazioni /g, ' e trascina in Applicazioni.');
html = html.replace(/<!-- Hidden element for Gatekeeper Command Copying -->[\s\S]*?<\/span>/g, '');

// Also clean up any lingering gatekeeper mentions in the text
html = html.replace(/<button type="button" class="btn-ghost btn-copy" data-copy-target="macos-gatekeeper-cmd"[^>]*>[\s\S]*?<\/button>/g, '');
html = html.replace(/Fix Gatekeeper Mac: <code>xattr -cr \/Applications\/Spitify\.app<\/code>/g, '');

fs.writeFileSync('website/index.html', html, 'utf-8');
console.log("HTML completely fixed!");
