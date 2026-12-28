const fs = require('fs');
let html = fs.readFileSync('website/index.html', 'utf-8');

html = html.replace(/\s*Verificato SHA-256<\/span>/g, '');
html = html.replace(/<!-- Hidden element for Gatekeeper Command Copying -->/g, '');
html = html.replace(/<span id="macos-gatekeeper-cmd".*?<\/span>/g, '');

fs.writeFileSync('website/index.html', html, 'utf-8');
console.log("HTML completely fixed 3!");
