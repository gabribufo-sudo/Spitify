import os
import glob

files = glob.glob('C:/Users/gabri/StudioProjects/Spitify/app/src/**/*.kt', recursive=True)
files = [f for f in files if '\\build\\' not in f]

replacements = {
    'â€¦': '…',
    'â€œ': '"',
    'â€': '"',
    'â€"': '—',
    'â€"': '–',
    'â€"': '-',
    'â€¢': '•',
    'â€™': '’',
    'â€˜': '‘',
    'â€º': '›',
    'â€¹': '‹',
    'â€°': '‰',
    'â€™': '™',
    'â€˜': '‘',
    'â€œ': '"',
    'Â«': '«',
    'Â»': '»',
    'Â·': '·',
}

for file in files:
    if '\\build\\' in file:
        continue
    try:
        with open(file, 'r', encoding='utf-8') as f:
            content = f.read()
        new_content = content
        for old, new in replacements.items():
            new_content = new_content.replace(old, new)
        if content != new_content:
            with open(file, 'w', encoding='utf-8') as f:
                f.write(new_content)
            print(f'Updated: {file}')
    except Exception as e:
        print(f'Error processing {file}: {e}')