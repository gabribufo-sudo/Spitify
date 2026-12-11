const sharp = require('sharp');
const fs = require('fs');
const path = require('path');

async function generateIcons() {
  const inputPath = path.join(__dirname, 'website', 'spitify-icon-512.png');
  const websiteDir = path.join(__dirname, 'website');
  const appResDir = path.join(__dirname, 'app', 'src', 'main', 'res');
  
  // Website icons
  const websiteSizes = [
    { name: 'icon-16.png', size: 16 },
    { name: 'icon-32.png', size: 32 },
    { name: 'icon-192.png', size: 192 },
    { name: 'icon-512.png', size: 512 },
    { name: 'apple-touch-icon.png', size: 180 },
  ];

  console.log('Generating website icons...');
  for (const { name, size } of websiteSizes) {
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(websiteDir, name));
    console.log(`  Generated ${name} (${size}x${size})`);
  }

  // Generate favicon.ico with multiple sizes
  await sharp(inputPath)
    .resize(16, 16, { fit: 'cover' })
    .toFile(path.join(websiteDir, 'favicon-16.png'));
  await sharp(inputPath)
    .resize(32, 32, { fit: 'cover' })
    .toFile(path.join(websiteDir, 'favicon-32.png'));
  await sharp(inputPath)
    .resize(48, 48, { fit: 'cover' })
    .toFile(path.join(websiteDir, 'favicon-48.png'));
  
  // Create favicon.ico using sharp (multiple sizes in one ico)
  await sharp(inputPath)
    .resize(256, 256, { fit: 'cover' })
    .toFile(path.join(websiteDir, 'favicon-256.png'));
  
  // Use sharp to create ico - but sharp doesn't support ico output directly
  // We'll just use the PNG as favicon.ico for now (browsers accept it)
  await sharp(inputPath)
    .resize(32, 32, { fit: 'cover' })
    .toFile(path.join(websiteDir, 'favicon.ico'));
  console.log('  Generated favicon.ico');

  // Android mipmap icons
  const mipmapDirs = [
    { dir: 'mipmap-mdpi', size: 48 },
    { dir: 'mipmap-hdpi', size: 72 },
    { dir: 'mipmap-xhdpi', size: 96 },
    { dir: 'mipmap-xxhdpi', size: 144 },
    { dir: 'mipmap-xxxhdpi', size: 192 },
  ];

  console.log('Generating Android mipmap icons...');
  for (const { dir, size } of mipmapDirs) {
    const dirPath = path.join(appResDir, dir);
    if (!fs.existsSync(dirPath)) {
      fs.mkdirSync(dirPath, { recursive: true });
    }
    
    // ic_launcher.png
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher.png'));
    
    // ic_launcher_round.png
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_round.png'));
    
    console.log(`  Generated ${dir}/ic_launcher.png (${size}x${size})`);
    console.log(`  Generated ${dir}/ic_launcher_round.png (${size}x${size})`);
  }

  // Also generate the black/white/desktop variants for mipmap-xxxhdpi
  const xxxhdpiDir = path.join(appResDir, 'mipmap-xxxhdpi');
  await sharp(inputPath)
    .resize(192, 192, { fit: 'cover' })
    .png({ compressionLevel: 9 })
    .toFile(path.join(xxxhdpiDir, 'ic_launcher_desktop.png'));
  
  // For black/white variants, we'll create simple colored versions
  // Black version (white logo on transparent)
  await sharp(inputPath)
    .resize(192, 192, { fit: 'cover' })
    .modulate({ brightness: 0 }) // Make black
    .png({ compressionLevel: 9 })
    .toFile(path.join(xxxhdpiDir, 'ic_launcher_black.png'));
  
  // White version
  await sharp(inputPath)
    .resize(192, 192, { fit: 'cover' })
    .modulate({ brightness: 2 }) // Make white
    .png({ compressionLevel: 9 })
    .toFile(path.join(xxxhdpiDir, 'ic_launcher_white.png'));
  
  // Round black/white
  await sharp(inputPath)
    .resize(192, 192, { fit: 'cover' })
    .modulate({ brightness: 0 })
    .png({ compressionLevel: 9 })
    .toFile(path.join(xxxhdpiDir, 'ic_launcher_round_black.png'));
  
  await sharp(inputPath)
    .resize(192, 192, { fit: 'cover' })
    .modulate({ brightness: 2 })
    .png({ compressionLevel: 9 })
    .toFile(path.join(xxxhdpiDir, 'ic_launcher_round_white.png'));
  
  // Desktop variants for other densities
  for (const { dir, size } of mipmapDirs) {
    const dirPath = path.join(appResDir, dir);
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_desktop.png'));
    
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .modulate({ brightness: 0 })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_black.png'));
    
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .modulate({ brightness: 2 })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_white.png'));
    
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .modulate({ brightness: 0 })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_round_black.png'));
    
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .modulate({ brightness: 2 })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_round_white.png'));
    
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(dirPath, 'ic_launcher_round_desktop.png'));
  }

  // Generate desktop app icons (Tauri)
  const tauriIconsDir = path.join(__dirname, 'desktop', 'src-tauri', 'icons');
  const tauriSizes = [
    { name: '32x32.png', size: 32 },
    { name: '64x64.png', size: 64 },
    { name: '128x128.png', size: 128 },
    { name: '128x128@2x.png', size: 256 },
    { name: '256x256.png', size: 256 }, // For icon.icns/icon.ico generation
    { name: '512x512.png', size: 512 },
  ];

  console.log('Generating Tauri desktop icons...');
  for (const { name, size } of tauriSizes) {
    await sharp(inputPath)
      .resize(size, size, { fit: 'cover' })
      .png({ compressionLevel: 9 })
      .toFile(path.join(tauriIconsDir, name));
    console.log(`  Generated ${name} (${size}x${size})`);
  }

  // Generate Windows icon.ico (multiple sizes)
  // We'll create a simple 256x256 PNG that can be used as icon.ico
  await sharp(inputPath)
    .resize(256, 256, { fit: 'cover' })
    .png({ compressionLevel: 9 })
    .toFile(path.join(tauriIconsDir, 'icon.png'));
  
  console.log('Icon generation complete!');
}

generateIcons().catch(err => {
  console.error('Error:', err);
  process.exit(1);
});