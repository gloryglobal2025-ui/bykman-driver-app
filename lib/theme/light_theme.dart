import 'package:flutter/material.dart';
import 'package:ride_sharing_user_app/theme/custom_theme_colors.dart';
ThemeData lightTheme = ThemeData(
    fontFamily: 'SFProText',
    // ByKman logo purple; white button labels retain strong contrast.
    primaryColor: const Color(0xFF150461),
    disabledColor: const Color(0xFFBABFC4),
    primaryColorDark: const Color(0xFF150461),
    brightness: Brightness.light,
    hintColor: const Color(0xFF9F9F9F),
    cardColor: Colors.white,

    extensions: <ThemeExtension<CustomThemeColors>>[
      CustomThemeColors.light()
  ],


  colorScheme: const ColorScheme.light(
      primary: Color(0xFFECE8FA),
      surface: Color(0xFFF3F3F3),
      error: Color(0xFFFF6767),
      secondary: Color(0xFF60061C),
      tertiary: Color(0xFF7CCD8B),
      tertiaryContainer: Color(0xFFC98B3E),
      secondaryContainer: Color(0xFFEE6464),
      onTertiary: Color(0xFFD9D9D9),
      onSecondary: Color(0xFFFFFFFF),
      onSecondaryContainer: Color(0xFFA8C5C1),
      onTertiaryContainer: Color(0xFF425956),
      outline: Color(0xFFA99AE8),
      onPrimaryContainer: Color(0xFFECE8FA),
      primaryContainer: Color(0xFFFFA800),
      onErrorContainer: Color(0xFFFFE6AD),
      onPrimary: Color(0xFF150461),
      surfaceTint: Color(0xFF0B9722),
      errorContainer: Color(0xFFF6F6F6),
      shadow: Color(0xFFECE8FA),
      surfaceContainer: Color(0xFF016ACD),
      secondaryFixedDim: Color(0xFF808080)


  ),
  textButtonTheme: TextButtonThemeData(style: TextButton.styleFrom(foregroundColor: const Color(0xFF150461))),

  textTheme: const TextTheme(
   displayLarge: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF202020)),
   displayMedium: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF393939)),
   displaySmall: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF282828)),
   bodyLarge: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF272727)),
    bodyMedium: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF334257)),
    bodySmall: TextStyle(fontWeight: FontWeight.w300, color: Color(0xFF1D2D2B)),
  )
);
