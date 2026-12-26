# 0002: Keep the whole look in one theme file

Date: 26 December 2026. Status: accepted.

## Problem

Every screen should share one look, in light and dark, and changing that look should not mean editing every screen.

## Options considered

1. **A UI library with its own theme**, such as Material UI or Ant Design. It brings ready-made components, but adds a large dependency and means rewriting ours.
2. **CSS variables in one file.** The site already used them, mixed in with the layout rules.

## Decision and why

CSS variables, in `frontend/src/styles/theme.css`. There is no new library, and dark mode only changes values. `app.css` holds layout and uses the names. A test fails if a colour appears in `app.css`, or if a listed text and background pair is hard to read in light or dark.

The fonts, Inter and Space Grotesk, are served from our own site, because the security policy blocks other sites. The saved theme is applied by `public/theme-init.js`, because the same policy blocks scripts written inside the page.

## What it costs

We maintain our own components. A new colour name needs a value for both light and dark.

## When to revisit

If we need many complex components, such as date ranges or drag and drop, that a library already does well.
