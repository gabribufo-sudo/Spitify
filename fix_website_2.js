const fs = require('fs');
let html = fs.readFileSync('website/index.html', 'utf-8');

html = html.replace(/<span class="badge badge-verified">[\s\S]*?<\/span>\s*<\/span>/g, '');
html = html.replace(/<span class="badge badge-verified">[\s\S]*?<\/span>/g, '');

html = html.replace(/<!-- INSTALLATION GUIDE SECTION -->[\s\S]*?<!-- FEATURES SECTION -->/g, '<!-- FEATURES SECTION -->');
html = html.replace(/<a href="#install" class="nav-link">Guida<\/a>/g, '');
html = html.replace(/<!-- Hidden element for Gatekeeper Command Copying -->[\s\S]*?<\/span>/g, '');

// Also clean up any lingering gatekeeper mentions in the text
html = html.replace(/<button type="button" class="btn-ghost btn-copy" data-copy-target="macos-gatekeeper-cmd"[^>]*>[\s\S]*?<\/button>/g, '');
html = html.replace(/Fix Gatekeeper Mac: <code>xattr -cr \/Applications\/Spitify\.app<\/code>/g, '');

fs.writeFileSync('website/index.html', html, 'utf-8');
console.log("HTML completely fixed!");
