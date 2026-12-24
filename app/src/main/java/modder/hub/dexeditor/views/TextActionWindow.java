/*
* Dex-Editor-Android an Advanced Dex Editor for Android 
* Copyright 2024-2025, developer-krushna
*
* Redistribution and use in source and binary forms, with or without
* modification, are permitted provided that the following conditions are
* met:
*
*     * Redistributions of source code must retain the above copyright
* notice, this list of conditions and the following disclaimer.
*     * Redistributions in binary form must reproduce the above
* copyright notice, this list of conditions and the following disclaimer
* in the documentation and/or other materials provided with the
* distribution.
*     * Neither the name of developer-krushna nor the names of its
* contributors may be used to endorse or promote products derived from
* this software without specific prior written permission.
*
* THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
* "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
* LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
* A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
* OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
* SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
* LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
* DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
* THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
* (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
* OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


*     Please contact Krushna by email mt.modder.hub@gmail.com if you need
*     additional information or have any questions
*/


package modder.hub.dexeditor.views;

import android.app.Activity;
import android.net.*;
import android.os.*;
import android.text.*;
import android.util.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import android.content.res.*;
import android.graphics.*;
import android.content.*;
import android.graphics.drawable.*;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.ImageViewCompat;
import com.google.android.material.color.MaterialColors;
import io.github.rosemoe.sora.event.*;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorTouchEventHandler;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.honey.product.R;
import io.github.techsubodh.ui.common.theme.ThemePackEditorColors;
import io.github.techsubodh.ui.common.theme.ThemeRegistry;
import io.github.techsubodh.plugins.ext.CodeEditorHandle;
import io.github.techsubodh.plugins.ext.EditorAction;
import io.github.techsubodh.plugins.ext.ExtensionIcons;
import io.github.techsubodh.plugins.ext.ExtensionRegistry;
import io.github.techsubodh.plugins.ipc.ExternalActions;
import io.github.techsubodh.plugins.ipc.PluginContracts;
import io.github.techsubodh.plugins.ipc.PluginTrust;
import io.github.techsubodh.ui.common.components.MpFeedback;
import modder.hub.dexeditor.activity.*;

/*
Author @developer-krushna
Code fixed/enhancement/some hidden ideas/comments by ChatGPT
*/


public class TextActionWindow extends EditorTextActionWindow implements View.OnLongClickListener {
	private static final long DISPLAY_DELAY = 200;
	private static final int MAX_DESCRIPTOR_SCAN = TextActionGoToHelper.MAX_DESCRIPTOR_SCAN;
	private final ItemClickCallBack actionCallback;
	private ImageButton copyButton;
	private ImageButton cutButton;
	private final CodeEditor codeEditor;
	private final boolean isEnabled;
	private String extractedTextWithLAndSemiColon;
	private ImageButton gotoButton;
	private final EditorTouchEventHandler touchEventHandler;
	private int lastEventCause;
	private int lastCursorPosition;
	private long lastScrollTime;
	private ImageButton longSelectButton;
	private ImageButton pasteButton;
	static final int JUMP_ICON_DARK_MODE_COLOR = 0xFFC7E4FC;
	static final int JUMP_ICON_LIGHT_MODE_COLOR = 0xFF1E88E5;
	private static final int DISABLED_ICON_ALPHA = 0x61;

	private final View rootView;
	private ImageButton selectAllButton;
	private String selectedText;
	private ImageButton translateButton;
	private ImageButton commentButton;
	private ImageButton shareButton;
	private ImageButton openLinkButton;
	private ImageButton customizeButton;
	private ImageButton deleteButton;
	private ImageButton arscIdButton;
	private ImageButton arscGotoIdButton;
	private ImageButton searchButton;
	private ImageButton moreButton;
	private android.widget.PopupMenu activeOverflowMenu;
	
	private final Map<String, ImageButton> buttonMap = new HashMap<>();
	private final ArrayList<String> menuItems = new ArrayList<>();
	private static final Set<String> VALID_TLDS = new HashSet<>();
	
	static {
		VALID_TLDS.add("com");
		VALID_TLDS.add("org");
		VALID_TLDS.add("net");
		VALID_TLDS.add("in");
		VALID_TLDS.add("cn");
		VALID_TLDS.add("io");
		VALID_TLDS.add("co");
		VALID_TLDS.add("ai");
	}
	
	
	public interface ItemClickCallBack {
		void onClickGoTo(View view, String text);
		void onClickTranslate(View view, String text);
		void onLongClickTranslate(View view);
		default void onClickSearch(View view, String selectedText) {
		}
		default TextActionGoToHelper.GoToCapability getGoToCapability() {
			return TextActionGoToHelper.GoToCapability.FULL_DEX;
		}
	}
	
	public interface ArscIdHandler {
		boolean isArscIdAvailable(String selectedText);
		void onArscIdClick(String selectedText);
		void onArscGotoIdClick(String selectedText);
	}
	
	private ArscIdHandler arscIdHandler;
	
	public void setArscIdHandler(ArscIdHandler handler) {
		this.arscIdHandler = handler;
		updateButtonStates();
	}
	
	public TextActionWindow(CodeEditor codeEditor) {
		this(codeEditor, null);
	}
	
	public TextActionWindow(final CodeEditor codeEditor, ItemClickCallBack actionCallback) {
		super(codeEditor);
		this.isEnabled = true;
		this.extractedTextWithLAndSemiColon = "";
		this.selectedText = null;
		this.codeEditor = codeEditor;
		this.actionCallback = actionCallback;
		this.touchEventHandler = codeEditor.getEventHandler();
		
		// Create root container
		FrameLayout rootContainer = new FrameLayout(codeEditor.getContext());
		this.rootView = rootContainer;
		
		// Load menu items from JSON
		loadMenuItemsFromJson();
		
		// Initialize buttons
		initializeButtons(rootContainer);
		
		// Apply theme-aware surface & button tints
		applyTheme();
		
		setContentView(rootContainer);
		setSize(0, (int) (this.codeEditor.getDpUnit() * 48.0f));
		getPopup().setElevation(this.codeEditor.getDpUnit() * 4.0f);
		
		updateButtonStates();
		
		// Event subscriptions
		codeEditor.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> onSelectionChanged(codeEditor, event, unsubscribe));
		
		codeEditor.subscribeEvent(ScrollEvent.class, (event, unsubscribe) -> onScrollEvent(event, unsubscribe));
		
		codeEditor.subscribeEvent(HandleStateChangeEvent.class, (event, unsubscribe) -> onHandleStateChanged(event, unsubscribe));
		
		codeEditor.subscribeEvent(LongPressEvent.class, (event, unsubscribe) -> onLongPressEvent(codeEditor, event, unsubscribe));
		
		getPopup().setAnimationStyle(R.style.text_action_popup_animation);
	}
	
	private void loadMenuItemsFromJson() {
		// 1. Initialize SharedPreferences
		SharedPreferences prefs = codeEditor.getContext()
		.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE);
		
		// 2. Check if config exists in SharedPreferences
		String jsonConfig = prefs.getString("menu_order", null);
		
		// 3. If not exists, save default config first
		if (jsonConfig == null) {
			jsonConfig = 
			"[" +
			"{\"id\":\"panel_btn_select_all\",\"title\":\"Select All\",\"disabled\":false}," +
			"{\"id\":\"panel_btn_copy\",\"title\":\"Copy\",\"disabled\":false}," +
			"{\"id\":\"panel_btn_paste\",\"title\":\"Paste\",\"disabled\":false}," +
			"{\"id\":\"id_btn\",\"title\":\"ID\",\"disabled\":false}," +
			"{\"id\":\"goto_id_btn\",\"title\":\"Goto ID\",\"disabled\":false}," +
			"{\"id\":\"goto_btn\",\"title\":\"Go To\",\"disabled\":false}," +
			"{\"id\":\"translate_btn\",\"title\":\"Translate\",\"disabled\":false}," +
			"{\"id\":\"panel_btn_cut\",\"title\":\"Cut\",\"disabled\":false}," +
			"{\"id\":\"comment_btn\",\"title\":\"Toggle comment\",\"disabled\":false}," +
			"{\"id\":\"openLink_btn\",\"title\":\"Open link\",\"disabled\":false}," +
			"{\"id\":\"share_btn\",\"title\":\"Share\",\"disabled\":false}," +
			"{\"id\":\"panel_btn_long_select\",\"title\":\"Long Select\",\"disabled\":false}," +
			"{\"id\":\"delete_btn\",\"title\":\"Delete\",\"disabled\":false}," +
			"{\"id\":\"customize_btn\",\"title\":\"Customize\",\"disabled\":false}" +
			"]";
			prefs.edit().putString("menu_order", jsonConfig).apply();
		}
		
		// 4. Parse the JSON (only using IDs as before)
		try {
			JSONArray jsonArray = new JSONArray(jsonConfig);
			menuItems.clear();
			
			for (int i = 0; i < jsonArray.length(); i++) {
				JSONObject item = jsonArray.getJSONObject(i);
				// Only add if not disabled; dedup so a duplicated persisted id
				// can never render two identical buttons.
				if (!item.optBoolean("disabled", false)) {
					String id = item.getString("id");
					if (id != null && !menuItems.contains(id)) menuItems.add(id);
				}
			}
			if (!menuItems.contains("id_btn") || !menuItems.contains("goto_id_btn")) {
				boolean allDisabledId = isMenuIdDisabled(jsonArray, "id_btn");
				boolean allDisabledGotoId = isMenuIdDisabled(jsonArray, "goto_id_btn");
				boolean inserted = false;
				if (!menuItems.contains("id_btn") && !allDisabledId) {
					menuItems.add(defaultInsertPosition(menuItems, null), "id_btn");
					inserted = true;
				}
				if (!menuItems.contains("goto_id_btn") && !allDisabledGotoId) {
					menuItems.add(defaultInsertPosition(menuItems, "id_btn"), "goto_id_btn");
					inserted = true;
				}
				if (inserted) {
					persistMenuItems(jsonArray);
				}
			}
		} catch (Exception e) {
			// Fallback to default order (without titles)
			menuItems.clear();
			menuItems.add("panel_btn_select_all");
			menuItems.add("panel_btn_copy");
			menuItems.add("panel_btn_paste");
			menuItems.add("id_btn");
			menuItems.add("goto_id_btn");
			menuItems.add("goto_btn");
			menuItems.add("translate_btn");
			menuItems.add("panel_btn_cut");
			menuItems.add("comment_btn");
			menuItems.add("openLink_btn");
			menuItems.add("share_btn");
			menuItems.add("panel_btn_long_select");
			menuItems.add("delete_btn");
			menuItems.add("customize_btn");
		}
	}
	
		private boolean isMenuIdDisabled(JSONArray jsonArray, String id) {
			try {
				for (int i = 0; i < jsonArray.length(); i++) {
					JSONObject item = jsonArray.getJSONObject(i);
					if (id.equals(item.optString("id"))) {
						return item.optBoolean("disabled", false);
					}
				}
			} catch (Exception ignored) {
			}
			return false;
		}
		
		private void persistMenuItems(JSONArray jsonArray) {
			try {
				for (String menuId : menuItems) {
					boolean found = false;
					for (int i = 0; i < jsonArray.length(); i++) {
						if (menuId.equals(jsonArray.getJSONObject(i).optString("id"))) {
							found = true;
							break;
						}
					}
					if (!found) {
						JSONObject item = new JSONObject();
						item.put("id", menuId);
						item.put("title", menuTitleFor(menuId));
						item.put("disabled", false);
						jsonArray.put(item);
					}
				}
				SharedPreferences prefs = codeEditor.getContext()
				.getSharedPreferences("editor_prefs", Context.MODE_PRIVATE);
				prefs.edit().putString("menu_order", jsonArray.toString()).apply();
			} catch (Exception ignored) {
			}
		}
		
		private String menuTitleFor(String menuId) {
			if ("id_btn".equals(menuId)) return "ID";
			if ("goto_id_btn".equals(menuId)) return "Goto ID";
			try {
				String pluginTitle = ExtensionRegistry.editorTitle(menuId);
				if (pluginTitle != null && !pluginTitle.isEmpty()) return pluginTitle;
			} catch (Exception ignored) {
			}
			try {
				ExternalActions.Entry entry = ExternalActions.findById(
						ExternalActions.editorEntries(codeEditor.getContext()), menuId);
				if (entry != null && entry.title != null && !entry.title.isEmpty()) {
					return entry.title;
				}
			} catch (Exception ignored) {
			}
			return menuId;
		}
		
		private int defaultInsertPosition(List<String> order, String afterId) {
			if (afterId != null) {
				int anchor = order.indexOf(afterId);
				if (anchor >= 0) return Math.min(anchor + 1, order.size());
			}
			int paste = order.indexOf("panel_btn_paste");
			if (paste >= 0) return Math.min(paste + 1, order.size());
			return Math.min(3, order.size());
		}
	
	private void initializeButtons(ViewGroup parent) {
		parent.removeAllViews();
		buttonMap.clear();
		Context context = codeEditor.getContext();

		float dp = codeEditor.getDpUnit();
		LinearLayout container = new LinearLayout(context);
		container.setOrientation(LinearLayout.HORIZONTAL);
		container.setGravity(Gravity.CENTER_VERTICAL);
		int hPad = Math.max(2, Math.round(4 * dp));
		container.setPadding(hPad, 0, hPad, 0);
		parent.addView(container, new FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

		// Get selectable borderless ripple background
		TypedValue outValue = new TypedValue();
		context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true);

		int buttonSize = Math.round(44 * dp);
		LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(buttonSize, buttonSize);

		// Primary MT Manager bar order: Search, Select All, Cut, Copy, More (⋮).
		// All secondary actions (including Translate, Paste, Range Search, Go To, etc.)
		// live cleanly inside the More (⋮) overflow menu so the bar stays compact and crisp.
		this.searchButton = createPrimaryButton(context, "search_btn",
				R.drawable.baseline_search_24, context.getString(android.R.string.search_go), params, outValue.resourceId);
		this.selectAllButton = createPrimaryButton(context, "panel_btn_select_all",
				R.drawable.ic_selectall_mt, context.getString(android.R.string.selectAll), params, outValue.resourceId);
		this.cutButton = createPrimaryButton(context, "panel_btn_cut",
				R.drawable.baseline_content_cut_24, context.getString(android.R.string.cut), params, outValue.resourceId);
		this.copyButton = createPrimaryButton(context, "panel_btn_copy",
				R.drawable.baseline_content_copy_24, context.getString(android.R.string.copy), params, outValue.resourceId);
		this.moreButton = createPrimaryButton(context, "more_btn",
				R.drawable.baseline_more_vert_24, context.getString(R.string.more_options), params, outValue.resourceId);

		container.addView(this.searchButton);
		container.addView(this.selectAllButton);
		container.addView(this.cutButton);
		container.addView(this.copyButton);
		container.addView(this.moreButton);

		// Secondary actions are displayed inside the More (⋮) overflow popup menu.
		this.pasteButton = null;
		this.gotoButton = null;
		this.translateButton = null;
		this.longSelectButton = null;
		this.commentButton = null;
		this.openLinkButton = null;
		this.shareButton = null;
		this.deleteButton = null;
		this.arscIdButton = null;
		this.arscGotoIdButton = null;
		this.customizeButton = null;
	}

	private ImageButton createPrimaryButton(Context context, String id, int iconRes,
	                                        String tooltip, LinearLayout.LayoutParams params,
	                                        int bgRes) {
		ImageButton button = new ImageButton(context);
		button.setTag(id);
		button.setLayoutParams(params);
		button.setBackgroundResource(bgRes);
		button.setImageResource(iconRes);
		button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
		int iconPad = Math.round(10 * codeEditor.getDpUnit());
		button.setPadding(iconPad, iconPad, iconPad, iconPad);
		button.setOnClickListener(this);
		setTooltipText(button, tooltip);
		buttonMap.put(id, button);
		return button;
	}

	/** Refreshes the popup surface and icon tints for the active theme. */
	public void applyTheme() {
		Context context = codeEditor.getContext();
		boolean dark = ThemeRegistry.isDarkTheme(context);
		int surfaceColor = dark ? 0xFF2E2E2E : 0xFFFFFFFF;
		int onSurfaceColor = dark ? 0xFFEAEAEA : 0xFF212121;
		int outlineColor = dark ? 0x33FFFFFF : 0x1F000000;

		float dp = codeEditor.getDpUnit();
		GradientDrawable backgroundDrawable = new GradientDrawable();
		backgroundDrawable.setCornerRadius(dp * 10.0f);
		backgroundDrawable.setColor(surfaceColor);
		backgroundDrawable.setStroke(Math.max(1, Math.round(dp * 0.75f)), outlineColor);
		rootView.setBackground(backgroundDrawable);
		rootView.setClipToOutline(true);
		rootView.setElevation(dp * 6.0f);
		getPopup().setElevation(dp * 6.0f);
		getPopup().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

		ColorStateList defaultTint = createIconTintList(onSurfaceColor);
		for (Map.Entry<String, ImageButton> entry : buttonMap.entrySet()) {
			ImageButton button = entry.getValue();
			if (button == null) continue;
			ImageViewCompat.setImageTintList(button, defaultTint);
		}
	}

	@Override
	protected void applyColorScheme() {
		if (this.codeEditor != null && this.rootView != null) {
			applyTheme();
		}
	}

	@Override
	public void displayWindow() {
		applyTheme();
		updateButtonStates();
		if (this.codeEditor == null || this.rootView == null) return;

		float dp = codeEditor.getDpUnit();
		int margin = Math.round(10 * dp);
		int editorW = codeEditor.getWidth();
		int editorH = codeEditor.getHeight();
		if (editorW <= 0 || editorH <= 0) return;

		// Measure our own rootView (Sora's base displayWindow() measures its unused parent rootView).
		int widthSpec = View.MeasureSpec.makeMeasureSpec(
				Math.max(0, editorW - 2 * margin), View.MeasureSpec.AT_MOST);
		int heightSpec = View.MeasureSpec.makeMeasureSpec(
				Math.round(48 * dp), View.MeasureSpec.EXACTLY);
		rootView.measure(widthSpec, heightSpec);

		int popupW = Math.min(rootView.getMeasuredWidth(), Math.max(0, editorW - 2 * margin));
		int popupH = Math.max(rootView.getMeasuredHeight(), Math.round(46 * dp));
		setSize(popupW, popupH);

		Cursor cursor = codeEditor.getCursor();
		RectF leftHandle;
		RectF rightHandle;
		int top;
		if (cursor.isSelected()) {
			leftHandle = codeEditor.getLeftHandleDescriptor().position;
			rightHandle = codeEditor.getRightHandleDescriptor().position;
			top = Math.min(computePopupTop(leftHandle, popupH, dp),
					computePopupTop(rightHandle, popupH, dp));
		} else {
			leftHandle = codeEditor.getInsertHandleDescriptor().position;
			top = computePopupTop(leftHandle, popupH, dp);
		}
		int maxTop = Math.max(margin, editorH - popupH - margin);
		top = Math.max(margin, Math.min(maxTop, top));

		float leftX = codeEditor.getOffset(cursor.getLeftLine(), cursor.getLeftColumn());
		float rightX = codeEditor.getOffset(cursor.getRightLine(), cursor.getRightColumn());
		int desiredLeft = Math.round(((leftX + rightX) * 0.5f) - (popupW * 0.5f));
		int maxLeft = Math.max(margin, editorW - popupW - margin);
		int left = Math.max(margin, Math.min(maxLeft, desiredLeft));

		setLocationAbsolutely(left, top);
		show();
	}

	private int computePopupTop(RectF handleRect, int popupH, float dp) {
		float lineTop = handleRect.top - codeEditor.getRowHeight();
		int above = Math.round(lineTop - popupH - 12 * dp);
		if (above >= Math.round(8 * dp)) {
			return above;
		}
		return Math.round(handleRect.bottom + 12 * dp);
	}

	/**
	 * Returns the accent tint for jump buttons ({@code goto_btn}, {@code goto_id_btn}):
	 * bluish white over dark surfaces so active jump actions stand out, and medium blue over
	 * light surfaces for readable contrast.
	 */
	public static int resolveJumpIconColor(int surfaceColor) {
		return ThemePackEditorColors.isColorDark(surfaceColor)
				? JUMP_ICON_DARK_MODE_COLOR
				: JUMP_ICON_LIGHT_MODE_COLOR;
	}

	static boolean isJumpButtonId(String buttonId) {
		return "goto_btn".equals(buttonId) || "goto_id_btn".equals(buttonId);
	}

	static int withAlpha(int argb, int alpha) {
		return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
	}

	private static ColorStateList createIconTintList(int enabledColor) {
		int disabledColor = withAlpha(enabledColor, DISABLED_ICON_ALPHA);
		return new ColorStateList(
				new int[][]{
						new int[]{-android.R.attr.state_enabled},
						new int[0]
				},
				new int[]{disabledColor, enabledColor}
		);
	}

	private static int resolveThemeAttrColor(Context context, int attr) {
		if (context == null) return 0;
		try {
			return MaterialColors.getColor(context, attr, 0);
		} catch (Exception ignored) {
			return 0;
		}
	}

	private record ButtonConfig(int iconRes, int tooltipRes) {
	}
	
	// Updated setTooltipText with null check. The content description is
	// set explicitly on every API level: tooltips only exist on API 26+,
	// so screen readers on API 23-25 would otherwise see unlabeled buttons.
	public static void setTooltipText(View view, String tooltipText) {
		if (view == null) return;
		view.setContentDescription(tooltipText);
		if (Build.VERSION.SDK_INT >= 26) {
			TooltipCompat.setTooltipText(view, tooltipText);
		}
	}
	
	
	@Override
	public void onClick(View view) {
		String buttonId = (String) view.getTag();
		if (buttonId == null) return;
		if ("more_btn".equals(buttonId)) {
			showOverflowMenu(view);
			return;
		}
		executeAction(buttonId, view);
		dismiss();
	}

	private void showOverflowMenu(View anchor) {
		Context context = codeEditor.getContext();
		if (context == null || anchor == null) return;
		try {
			if (activeOverflowMenu != null) {
				activeOverflowMenu.dismiss();
			}
		} catch (Exception ignored) {
		}
		Cursor cursor = codeEditor.getCursor();
		boolean selected = cursor.isSelected();
		boolean editable = codeEditor.isEditable();
		String selText = selected ? getSelectedText(codeEditor.getText(), cursor.getLeft(), cursor.getRight()) : null;

		android.widget.PopupMenu popup = new android.widget.PopupMenu(context, anchor);
		activeOverflowMenu = popup;
		Menu menu = popup.getMenu();

		List<String> overflowIds = new ArrayList<>();
		if (editable) {
			MenuItem pasteItem = menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), android.R.string.paste);
			pasteItem.setEnabled(codeEditor.hasClip());
			overflowIds.add("panel_btn_paste");
		}
		if (selected) {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), "Range Search");
			overflowIds.add("range_search_btn");

			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.translate);
			overflowIds.add("translate_btn");
		}
		if (getGoToCapability() != TextActionGoToHelper.GoToCapability.NONE
				&& extractedTextWithLAndSemiColon != null
				&& !"NotAvailable".equals(extractedTextWithLAndSemiColon)) {
			int labelRes = extractedTextWithLAndSemiColon.startsWith("\"")
					? R.string.trace_to_method : R.string.go_to;
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), labelRes);
			overflowIds.add("goto_btn");
		}
		if (selected && arscIdHandler != null && selText != null) {
			try {
				if (arscIdHandler.isArscIdAvailable(selText)) {
					menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.arsc_copy_id);
					overflowIds.add("id_btn");
					menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.arsc_goto_id);
					overflowIds.add("goto_id_btn");
				}
			} catch (Exception ignored) {
			}
		}
		if (editable) {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.comment);
			overflowIds.add("comment_btn");
		}
		if (selected && editable) {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.delete);
			overflowIds.add("delete_btn");
		}
		if (selected && isLink(selText)) {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.link);
			overflowIds.add("openLink_btn");
		}
		if (selected) {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.share_text);
			overflowIds.add("share_btn");
		} else {
			menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.long_select);
			overflowIds.add("panel_btn_long_select");
		}

		// Enabled third-party plugin actions
		int pluginCount = 0;
		for (String id : menuItems) {
			if (pluginCount >= MAX_PLUGIN_TOOLBAR_ITEMS) break;
			if (isBuiltInMenuId(id)) continue;
			String title = menuTitleFor(id);
			if (title != null && !title.equals(id)) {
				menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), title);
				overflowIds.add(id);
				pluginCount++;
			}
		}

		menu.add(Menu.NONE, overflowIds.size(), overflowIds.size(), R.string.customize);
		overflowIds.add("customize_btn");

		popup.setOnMenuItemClickListener(item -> {
			int idx = item.getItemId();
			if (idx >= 0 && idx < overflowIds.size()) {
				executeAction(overflowIds.get(idx), anchor);
			}
			dismiss();
			return true;
		});
		popup.setOnDismissListener(p -> {
			if (activeOverflowMenu == p) {
				activeOverflowMenu = null;
			}
		});
		try {
			popup.show();
		} catch (Exception ignored) {
		}
	}

	private static boolean isBuiltInMenuId(String id) {
		return "panel_btn_select_all".equals(id)
				|| "panel_btn_copy".equals(id)
				|| "panel_btn_paste".equals(id)
				|| "panel_btn_cut".equals(id)
				|| "goto_btn".equals(id)
				|| "translate_btn".equals(id)
				|| "comment_btn".equals(id)
				|| "openLink_btn".equals(id)
				|| "share_btn".equals(id)
				|| "panel_btn_long_select".equals(id)
				|| "delete_btn".equals(id)
				|| "id_btn".equals(id)
				|| "goto_id_btn".equals(id)
				|| "customize_btn".equals(id);
	}

	private void executeAction(String buttonId, View view) {
		Cursor cursor = this.codeEditor.getCursor();
		if (buttonId == null) return;
		if (runPluginAction(buttonId)) {
			return;
		}

		switch (buttonId) {
			case "search_btn":
			case "range_search_btn": {
				String sel = cursor.isSelected()
						? getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight())
						: "";
				if (this.actionCallback != null) {
					this.actionCallback.onClickSearch(view, sel == null ? "" : sel);
				}
				break;
			}
			case "panel_btn_select_all":
			this.codeEditor.selectAll();
			break;
			case "panel_btn_cut":
			if (cursor.isSelected()) {
				this.codeEditor.cutText();
			}
			break;
			case "panel_btn_copy":
			this.codeEditor.copyText();
			this.codeEditor.setSelection(cursor.getRightLine(), cursor.getRightColumn());
			break;
			case "panel_btn_paste":
			this.codeEditor.pasteText();
			this.codeEditor.setSelection(cursor.getRightLine(), cursor.getRightColumn());
			break;
			case "panel_btn_long_select":
			this.codeEditor.beginLongSelect();
			break;
			case "goto_btn":
			if (this.actionCallback != null) {
				this.actionCallback.onClickGoTo(view, this.extractedTextWithLAndSemiColon);
			}
			break;
			case "comment_btn" :
			toggleComment();
			break;
			case "delete_btn" :
			this.codeEditor.deleteText();
			break;
			case "id_btn" :
			if (cursor.isSelected() && arscIdHandler != null) {
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				if (selectedText != null) {
					arscIdHandler.onArscIdClick(selectedText);
				}
			}
			break;
			case "goto_id_btn" :
			if (cursor.isSelected() && arscIdHandler != null) {
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				if (selectedText != null) {
					arscIdHandler.onArscGotoIdClick(selectedText);
				}
			}
			break;
			case "customize_btn" :
			Intent intent = new Intent(codeEditor.getContext(), EditFloatingMenusActivity.class);
			codeEditor.getContext().startActivity(intent);
			break;
			case "share_btn" :
			if (cursor.isSelected()) {
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				this.selectedText = selectedText;
				if (selectedText != null) {
					try{
						Intent shareIntent = new Intent(Intent.ACTION_SEND);
						shareIntent.setType("text/plain");
						shareIntent.putExtra(Intent.EXTRA_TEXT, selectedText);
						codeEditor.getContext().startActivity(Intent.createChooser(shareIntent, "Share Text"));
					}catch(Exception e){}
				}
			}
			break;
			case "openLink_btn" :
			if (cursor.isSelected()) {
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				this.selectedText = selectedText;
				if (selectedText != null) {
					openLinkInBrowser(codeEditor.getContext(), selectedText);
				}
			}
			break;
			case "translate_btn":
			if (cursor.isSelected()) {
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				this.selectedText = selectedText;
				if (selectedText != null && this.actionCallback != null) {
					this.actionCallback.onClickTranslate(view, selectedText);
				}
			}
			break;
		}
	}

	@Override
	public void dismiss() {
		try {
			if (activeOverflowMenu != null) {
				activeOverflowMenu.dismiss();
				activeOverflowMenu = null;
			}
		} catch (Exception ignored) {
		}
		super.dismiss();
	}

	private Consumer<Intent> externalRunner;

	/** Source entry of the plugin the last request was dispatched to. */
	private ExternalActions.Entry pendingExternalEntry;

	/** Upper bound of plugin buttons rendered in the floating toolbar. */
	private static final int MAX_PLUGIN_TOOLBAR_ITEMS = 24;

	/** Bridge for external editor plugins (set by the hosting fragment). */
	public void setExternalRunner(Consumer<Intent> runner) {
		this.externalRunner = runner;
	}

	private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
		if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
		MpFeedback.show(activity, activity.getString(resId), null);
	}

	private static Activity asActivity(Context context) {
		Context current = context;
		while (current instanceof android.content.ContextWrapper wrapper) {
			if (current instanceof Activity activity) return activity;
			current = wrapper.getBaseContext();
		}
		return current instanceof Activity activity ? activity : null;
	}

	private boolean runPluginAction(String buttonId) {
		EditorAction ext = null;
		try {
			ext = ExtensionRegistry.findEditor(buttonId);
		} catch (Exception ignored) {
		}
		if (ext != null) {
			try {
				ext.run(new CodeEditorHandle(this.codeEditor));
			} catch (Exception ignored) {
			}
			return true;
		}
		// External (out-of-process) editor action: send text out, apply the
		// returned replacement. Needs the fragment's result launcher bridge.
		if (externalRunner == null) return false;
		ExternalActions.Entry found = null;
		try {
			Context ctx = codeEditor.getContext();
			found = ExternalActions.findById(ExternalActions.editorEntries(ctx), buttonId);
		} catch (Exception ignored) {
		}
		if (found == null) return false;
		final ExternalActions.Entry entry = found;
		try {
			Context ctx = codeEditor.getContext();
			if (!(ctx instanceof Activity)) return false;
			Activity activity = (Activity) ctx;
			CodeEditorHandle handle = new CodeEditorHandle(this.codeEditor);
			String selected = handle.selectedText();
			// The plugin result replaces the whole selection, so an oversized
			// selection must not be sent truncated: decline the launch with a
			// message instead of an unsafe transform. Selection and full text
			// are capped independently (150 KiB each), keeping the combined
			// extras well under the binder budget.
			if (selected != null && selected.getBytes(StandardCharsets.UTF_8).length
					> PluginContracts.MAX_FULL_TEXT_BYTES) {
				try {
					feedback(activity, R.string.editor_selection_too_large);
				} catch (Exception ignored) {
				}
				return true;
			}
			// Shared builder picks the entry's own public action (generic hook
			// or legacy editor action) plus plugin/hook/contract and theme
			// extras; the same selection/full-text bounds as before apply.
			Intent intent = ExternalActions.intent(ctx, entry,
					PluginContracts.ACTION_EDITOR);
			intent.putExtra(PluginContracts.EXTRA_SELECTED_TEXT,
					selected == null ? "" : selected);
			String full = handle.fullText();
			if (full != null && full.getBytes(StandardCharsets.UTF_8).length
					<= PluginContracts.MAX_FULL_TEXT_BYTES) {
				intent.putExtra(PluginContracts.EXTRA_FULL_TEXT, full);
			}
			PluginTrust.ensureTrusted(activity, entry.plugin, () -> {
				try {
					pendingExternalEntry = entry;
					externalRunner.accept(intent);
				} catch (Exception ignored) {
				}
			});
		} catch (Exception ignored) {
			return false;
		}
		return true;
	}

	/** Applies an external editor plugin result (called by the fragment). */
	public void applyExternalEditorResult(int resultCode, Intent data) {
		try {
			Context ctx = codeEditor.getContext();
			pendingExternalEntry = null;
            if (resultCode != Activity.RESULT_OK || data == null) return;

			CodeEditorHandle handle = new CodeEditorHandle(this.codeEditor);
			if (data.hasExtra(PluginContracts.EXTRA_REPLACE_SELECTION)) {
				String replacement = data.getStringExtra(PluginContracts.EXTRA_REPLACE_SELECTION);
				if (replacement != null) handle.replaceSelection(replacement);
			}
			if (data.hasExtra(PluginContracts.EXTRA_SET_FULL_TEXT)) {
				String full = data.getStringExtra(PluginContracts.EXTRA_SET_FULL_TEXT);
				if (full != null) handle.setFullText(full);
			}
		} catch (Exception ignored) {
		}
	}
	
	@Override
	public boolean onLongClick(View view) {
		String buttonId = (String) view.getTag();
		if ("translate_btn".equals(buttonId) && this.actionCallback != null) {
			this.actionCallback.onLongClickTranslate(view);
			dismiss();
			return true;
		}
		return false;
	}
	
	private void onScrollEvent(ScrollEvent scrollEvent, Unsubscribe unsubscribe) {
		long lastScrollTime = this.lastScrollTime;
		long currentTime = System.currentTimeMillis();
		this.lastScrollTime = currentTime;
		if (currentTime - lastScrollTime >= DISPLAY_DELAY || this.lastEventCause == 6) {
			return;
		}
		postDisplayWindow();
	}
	
	private void onHandleStateChanged(HandleStateChangeEvent handleStateChangeEvent, Unsubscribe unsubscribe) {
		if (handleStateChangeEvent.isHeld()) {
			postDisplayWindow();
		}
	}
	
	private void onLongPressEvent(CodeEditor codeEditor, LongPressEvent longPressEvent, Unsubscribe unsubscribe) {
		if (codeEditor.getCursor().isSelected() && this.lastEventCause == 6) {
			int index = longPressEvent.getIndex();
			if (index >= codeEditor.getCursor().getLeft() && index <= codeEditor.getCursor().getRight()) {
				this.lastEventCause = 0;
				displayWindow();
			}
			longPressEvent.intercept(2);
		}
	}
	
	private void onSelectionChanged(CodeEditor codeEditor, SelectionChangeEvent selectionChangeEvent, Unsubscribe unsubscribe) {
		updateButtonStates();

		TextActionGoToHelper.GoToCapability capability = getGoToCapability();
		if (capability == TextActionGoToHelper.GoToCapability.NONE) {
			this.extractedTextWithLAndSemiColon = "NotAvailable";
			updateGoToButtonUi("NotAvailable");
			return;
		}

		int line = codeEditor.getCursor().getLeftLine();
		int column = codeEditor.getCursor().getLeftColumn();
		int lineLen = codeEditor.getText().getColumnCount(line);
		String lineText = lineLen <= MAX_DESCRIPTOR_SCAN
				? codeEditor.getText().getLine(line).toString()
				: null;

		String selectionText = null;
		if (capability == TextActionGoToHelper.GoToCapability.FULL_DEX && codeEditor.getCursor().isSelected()) {
			int start = codeEditor.getCursor().getLeft();
			int end = codeEditor.getCursor().getRight();
			if (end >= start && (end - start) <= MAX_DESCRIPTOR_SCAN) {
				selectionText = getSelectedText(codeEditor.getText(), start, end);
			}
		}

		String extractedText = TextActionGoToHelper.resolveGoToTarget(capability, lineText, column, selectionText);
		this.extractedTextWithLAndSemiColon = extractedText;
		updateGoToButtonUi(extractedText);
	}

	private TextActionGoToHelper.GoToCapability getGoToCapability() {
		return this.actionCallback != null
				? this.actionCallback.getGoToCapability()
				: TextActionGoToHelper.GoToCapability.NONE;
	}

	private void updateGoToButtonUi(String extractedText) {
		if (gotoButton == null) return;
		boolean available = extractedText != null && !"NotAvailable".equals(extractedText);
		gotoButton.setVisibility(available ? View.VISIBLE : View.GONE);
		if (available) {
			if (extractedText.startsWith("\"")) {
				setTooltipText(gotoButton, codeEditor.getContext().getString(R.string.trace_to_method));
			} else {
				setTooltipText(gotoButton, codeEditor.getContext().getString(R.string.go_to));
			}
		}
	}

	public static String resolveGoToTarget(TextActionGoToHelper.GoToCapability capability,
	                                       String lineText, int column, String selectedText) {
		return TextActionGoToHelper.resolveGoToTarget(capability, lineText, column, selectedText);
	}
	
	private void onHandleStateChangedFinal(final CodeEditor codeEditor, HandleStateChangeEvent handleStateChangeEvent, Unsubscribe unsubscribe) {
		if (handleStateChangeEvent.getEditor().getCursor().isSelected() || handleStateChangeEvent.getHandleType() != 0 || handleStateChangeEvent.isHeld()) {
			return;
		}
		displayWindow();
		codeEditor.postDelayedInLifecycle(new Runnable() {
			@Override
			public void run() {
				if (!codeEditor.getEventHandler().shouldDrawInsertHandle() && !codeEditor.getCursor().isSelected()) {
					TextActionWindow.this.dismiss();
				} else if (codeEditor.getCursor().isSelected()) {
				} else {
					codeEditor.postDelayedInLifecycle(this, 100L);
				}
			}
		}, 100L);
	}
	
	
	private void updateButtonStates() {
		updatePasteButtonState();
		updateCopyButtonVisibility();
		updateTranslateButtonVisibility();
		updatePasteButtonVisibility();
		updateCutButtonVisibility();
		updateLongSelectButtonVisibility();
		updateDeleteButtonVisibility();
		updateShareButtonVisibility();
		updateOpenLinkButtonVisibility();
		updateCommentButtonVisibility();
		updateArscIdButtonsVisibility();
		if (getGoToCapability() == TextActionGoToHelper.GoToCapability.NONE) {
			updateGoToButtonUi("NotAvailable");
		}
	}
	
	private void updateArscIdButtonsVisibility() {
		int visibility = View.GONE;
		if (arscIdHandler != null && this.codeEditor.getCursor().isSelected()) {
			try {
				Cursor cursor = this.codeEditor.getCursor();
				String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
				if (selectedText != null && arscIdHandler.isArscIdAvailable(selectedText)) {
					visibility = View.VISIBLE;
				}
			} catch (Exception ignored) {
			}
		}
		if (arscIdButton != null) {
			arscIdButton.setVisibility(visibility);
		}
		if (arscGotoIdButton != null) {
			arscGotoIdButton.setVisibility(visibility);
		}
	}
	
	private void updatePasteButtonState() {
			if (this.pasteButton != null) this.pasteButton.setEnabled(this.codeEditor.hasClip());
	}
	
	private void updateCopyButtonVisibility() {
		int visibility;
		if (this.codeEditor.getCursor().isSelected()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(copyButton != null){
			this.copyButton.setVisibility(visibility);
		}
	}
	
	private void updateOpenLinkButtonVisibility() {
		int visibility;
		Cursor cursor = this.codeEditor.getCursor();
		
		if (cursor.isSelected()) {
			String selectedText = getSelectedText(this.codeEditor.getText(), cursor.getLeft(), cursor.getRight());
			if(isLink(selectedText)){
				visibility = View.VISIBLE;
			} else {
				visibility = View.GONE;
			}
		} else {
			visibility = View.GONE;
		}
		if(openLinkButton != null){
			this.openLinkButton.setVisibility(visibility);
		}
	}
	
	private void updateDeleteButtonVisibility() {
		int visibility;
		if (this.codeEditor.getCursor().isSelected() && this.codeEditor.isEditable()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(deleteButton != null){
			this.deleteButton.setVisibility(visibility);
		}
	}
	
	private void updateCommentButtonVisibility(){
		int visibility;
		if (this.codeEditor.isEditable()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(commentButton != null){
			this.commentButton.setVisibility(visibility);
		}
	}
	
	private void updateShareButtonVisibility() {
		int visibility;
		if (this.codeEditor.getCursor().isSelected()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(shareButton != null){
			this.shareButton.setVisibility(visibility);
		}
	}
	
	private void updateTranslateButtonVisibility() {
		int visibility;
		if (this.codeEditor.getCursor().isSelected()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(translateButton != null){
			this.translateButton.setVisibility(visibility);
		}
	}
	
	private void updatePasteButtonVisibility() {
		int visibility;
		if (this.codeEditor.isEditable()) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
		if(pasteButton != null){
			this.pasteButton.setVisibility(visibility);
		}
	}
	
	
	private void updateCutButtonVisibility() {
		int visibility;
		boolean isSelected = this.codeEditor.getCursor().isSelected();
		boolean isEditable = this.codeEditor.isEditable();
		
		if (isSelected && isEditable) {
			visibility = View.VISIBLE;
		} else {
			visibility = View.GONE;
		}
			if (this.cutButton != null) this.cutButton.setVisibility(visibility);
	}
	
	
	private void updateLongSelectButtonVisibility() {
		// If the text is selected then gone the long select button else show
		if(longSelectButton != null){
			if (this.codeEditor.getCursor().isSelected()) {
				this.longSelectButton.setVisibility(View.GONE);
			} else {
				this.longSelectButton.setVisibility(View.VISIBLE);
			}
		}
	}
	
	public void toggleComment() {
		final CodeEditor editor = this.codeEditor;
		final Content text = editor.getText();
		final Cursor cursor = editor.getCursor();
		
		text.beginBatchEdit();
		try {
			if (cursor.isSelected()) {
				int startLine = cursor.getLeftLine();
				int endLine = cursor.getRightLine();
				
				// Phase 1: Check comment state (single pass)
				boolean allCommented = true;
				int[] firstCharPositions = new int[endLine - startLine + 1];
				
				for (int i = 0, line = startLine; line <= endLine; line++, i++) {
					String lineStr = text.getLineString(line);
					firstCharPositions[i] = getFirstNonWhitespace(lineStr);
					
					if (firstCharPositions[i] < lineStr.length() && 
					lineStr.charAt(firstCharPositions[i]) != '#') {
						allCommented = false;
					}
				}
				
				// Phase 2: Apply changes (single pass)
				for (int i = 0, line = startLine; line <= endLine; line++, i++) {
					int firstCharPos = firstCharPositions[i];
					String lineStr = text.getLineString(line);
					
					if (firstCharPos >= lineStr.length()) continue;
					
					if (allCommented) {
						if (lineStr.charAt(firstCharPos) == '#') {
							int endPos = firstCharPos + 1;
							if (endPos < lineStr.length() && lineStr.charAt(endPos) == ' ') {
								endPos++;
							}
							text.delete(line, firstCharPos, line, endPos);
						}
					} else {
						if (lineStr.charAt(firstCharPos) != '#') {
							text.insert(line, firstCharPos, "# ");
						}
					}
				}
				
				// Restore selection
				editor.setSelectionRegion(startLine, 0, endLine, text.getColumnCount(endLine));
			} else {
				// Optimized single line version
				int line = cursor.getLeftLine();
				String lineStr = text.getLineString(line);
				int firstCharPos = getFirstNonWhitespace(lineStr);
				
				if (firstCharPos < lineStr.length()) {
					if (lineStr.charAt(firstCharPos) == '#') {
						int endPos = firstCharPos + 1;
						if (endPos < lineStr.length() && lineStr.charAt(endPos) == ' ') {
							endPos++;
						}
						text.delete(line, firstCharPos, line, endPos);
					} else {
						text.insert(line, firstCharPos, "# ");
					}
				}
			}
		} finally {
			text.endBatchEdit();
		}
	}
	
	private int getFirstNonWhitespace(String line) {
		for (int i = 0; i < line.length(); i++) {
			char c = line.charAt(i);
			if (c != ' ' && c != '\t') {
				return i;
			}
		}
		return line.length();
	}
	
	
	public static void openLinkInBrowser(Context context, String url) {
		if (context == null || TextUtils.isEmpty(url)) {
			return;
		}
		String normalizedUrl = normalizeUrl(url);
		if (normalizedUrl == null) {
			return;
		}
		try {
			Intent intent = new Intent(Intent.ACTION_VIEW);
			intent.setData(Uri.parse(normalizedUrl));
			context.startActivity(intent);
		} catch (Exception e) {
			Activity activity = asActivity(context);
			if (activity != null) {
				feedback(activity, R.string.editor_no_browser_available);
			} else {
				Toast.makeText(context, R.string.editor_no_browser_available, Toast.LENGTH_SHORT).show();
			}
		}
	}
	
	protected String getSelectedText(@NonNull CharSequence charSequence, int start, int end) {
		if (end < start) {
			return null;
		}
		return charSequence instanceof Content ? ((Content) charSequence).substring(start, end) : charSequence.subSequence(start, end).toString();
	}
	
	private void postDisplayWindow() {
		if (isShowing()) {
			dismiss();
			if (this.codeEditor.getCursor().isSelected()) {
				this.codeEditor.postDelayedInLifecycle(new Runnable() {
					@Override
					public void run() {
						if (!TextActionWindow.this.touchEventHandler.hasAnyHeldHandle() && !TextActionWindow.this.codeEditor.getSnippetController().isInSnippet() && System.currentTimeMillis() - TextActionWindow.this.lastScrollTime > DISPLAY_DELAY && TextActionWindow.this.codeEditor.getScroller().isFinished()) {
							TextActionWindow.this.displayWindow();
						} else {
							TextActionWindow.this.codeEditor.postDelayedInLifecycle(this, DISPLAY_DELAY);
						}
					}
				}, DISPLAY_DELAY);
			}
		}
	}
	
	public String extractTextWithLAndSemiColon(String text, int position) {
		return TextActionGoToHelper.extractSmaliDescriptorOrMember(text, position);
	}

	public static String extractStringLiteral(String lineText, int position) {
		return TextActionGoToHelper.extractStringLiteral(lineText, position);
	}

	public static String extractSmaliLabel(String text, int position) {
		return TextActionGoToHelper.extractSmaliLabel(text, position);
	}
	
	public static boolean isLink(String text) {
		if (TextUtils.isEmpty(text)) {
			return false;
		}
		
		// Check for full URLs with protocol
		String urlRegex = "^(https?|ftp)://[\\w.-]+(\\.[a-zA-Z]{2,})+[/\\w.-]*$";
		
		// Check for simple domains (without protocol)
		String domainRegex = "^([\\w-]+\\.)+([a-zA-Z]{2,})$";
		
		Pattern urlPattern = Pattern.compile(urlRegex, Pattern.CASE_INSENSITIVE);
		Pattern domainPattern = Pattern.compile(domainRegex, Pattern.CASE_INSENSITIVE);
		
		if (urlPattern.matcher(text).matches()) {
			return true;
		}
		
		if (domainPattern.matcher(text).matches()) {
			String tld = text.substring(text.lastIndexOf('.') + 1).toLowerCase();
			return VALID_TLDS.contains(tld);
		}
		
		if (text.toLowerCase().startsWith("www.")) {
			String rest = text.substring(4);
			if (domainPattern.matcher(rest).matches()) {
				String tld = rest.substring(rest.lastIndexOf('.') + 1).toLowerCase();
				return VALID_TLDS.contains(tld);
			}
		}
		
		return false;
	}
	
	public static String normalizeUrl(String text) {
		if (TextUtils.isEmpty(text)) {
			return null;
		}
		
		// If already starts with http:// or https://
		if (text.toLowerCase().startsWith("http://") || 
		text.toLowerCase().startsWith("https://")) {
			return text;
		}
		
		// If starts with www.
		if (text.toLowerCase().startsWith("www.")) {
			return "http://" + text;
		}
		
		// If it's a valid domain without prefix
		if (isLink(text) && text.contains(".")) {
			return "http://" + text;
		}
		
		return null;
	}
	
	
	
	public static void applyRippleEffect(View view, String backgroundColor, String strokeColor, double cornerRadius, double strokeWidth, String rippleColor) {
		GradientDrawable gradientDrawable = new GradientDrawable();
		gradientDrawable.setColor(Color.parseColor(backgroundColor));
		gradientDrawable.setCornerRadius((float) cornerRadius);
		gradientDrawable.setStroke((int) strokeWidth, Color.parseColor("#" + rippleColor.replace("#", "")));
		view.setBackground(new RippleDrawable(new ColorStateList(new int[][]{new int[0]}, new int[]{Color.parseColor("#FF757575")}), gradientDrawable, null));
		view.setElevation(5.0f);
	}
}
